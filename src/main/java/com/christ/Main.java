package com.christ;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Level;

import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.NonBlockingReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.christ.Agent.Agent;
import com.christ.compact.CompactionStrategy;
import com.christ.compact.LoggingDecorator;
import com.christ.compact.SlidingWindow;
import com.christ.provider.GroqAdapter;
import com.christ.provider.LlmClient;
import com.christ.subagent.CodeReviewSubagent;
import com.christ.subagent.ResearchSubagent;
import com.christ.tool.BashTool;
import com.christ.tool.CalculadoraTool;
import com.christ.tool.DelegateTool;
import com.christ.tool.Tool;
import com.christ.tool.ToolRegistry;
import com.christ.tool.WebFetchTool;
import com.christ.ui.AnsiTui;
import com.christ.ui.ApprovalGate;
import com.christ.ui.StdoutPipe;

public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    // ── Estado de la máquina de estados ───────────────────────────────────
    enum TuiState { IDLE, RUNNING, AWAITING_APPROVAL }

    /*
     * volatile: escrito por el hilo del agente (RUNNING, AWAITING_APPROVAL)
     * y leído por el hilo principal. volatile garantiza visibilidad inmediata
     * entre hilos sin synchronized.
     */
    private static volatile TuiState state = TuiState.IDLE;

    // ── System prompt ──────────────────────────────────────────────────────
    private static final String SYSTEM_PROMPT =
        "Eres el Orquestador Principal. Tienes herramientas a tu disposición, pero " +
        "SOLO DEBES USARLAS SI la petición explícita del usuario lo requiere.\n" +
        "Reglas:\n" +
        "- Si el usuario pide una suma, usa 'sumar_numeros'.\n" +
        "- SOLO usa 'delegate_research' si el usuario pide buscar información en internet.\n" +
        "- SOLO usa 'delegate_codereview' si el usuario pide revisar código.\n" +
        "NUNCA uses herramientas sin relación con la pregunta exacta del usuario.";

    public static void main(String[] args) {
        java.util.logging.Logger.getLogger("org.jline").setLevel(Level.OFF);

        try {
            // ── 1. Terminal JLine3 (solo para modo raw y tamaño) ───────────
            Terminal terminal = TerminalBuilder.builder()
                .system(true)
                .encoding(StandardCharsets.UTF_8)
                .build();

            int width  = Math.max(80,  terminal.getWidth());
            int height = Math.max(24, terminal.getHeight());

            // ── 2. TUI y pipe ──────────────────────────────────────────────
            /*
             * ORDEN CRÍTICO:
             *   1. Guardar realStdout ANTES de instalar el pipe
             *   2. Crear AnsiTui con realStdout
             *   3. Instalar StdoutPipe para capturar System.out del agente
             *
             * Si instalamos el pipe antes de crear AnsiTui, los escape codes
             * de AnsiTui se redirigen al pipe y nunca llegan al terminal.
             */
            PrintStream realStdout = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            AnsiTui tui = new AnsiTui(realStdout, width, height);

            StdoutPipe.install(linea -> tui.appendLine(linea));

            // Manejar redimensionado del terminal
            terminal.handle(Terminal.Signal.WINCH, signal -> {
                int w = Math.max(80,  terminal.getWidth());
                int h = Math.max(24, terminal.getHeight());
                tui.resize(w, h);
            });

            // ── 3. API key ─────────────────────────────────────────────────
            String apiKey = System.getenv("GROQ_API_KEY");
            if (apiKey == null || apiKey.isEmpty()) {
                tui.exit();
                log.error("No se pudo iniciar: falta la variable de entorno GROQ_API_KEY");
                System.err.println("[Error] Falta GROQ_API_KEY");
                System.exit(1);
            }

            // ── 4. Dependencias ────────────────────────────────────────────
            LlmClient          client = new GroqAdapter(apiKey, "llama-3.1-8b-instant");
            CompactionStrategy comp   = new LoggingDecorator(new SlidingWindow(8));

            List<Tool> researchTools = List.of(new WebFetchTool());
            List<Tool> reviewTools   = List.of(new BashTool());

            ResearchSubagent   researchSubagent = new ResearchSubagent(client, researchTools, comp);
            CodeReviewSubagent reviewSubagent   = new CodeReviewSubagent(client, reviewTools, comp);

            ToolRegistry registry = new ToolRegistry();
            registry.register(new CalculadoraTool());
            registry.register(new DelegateTool(researchSubagent));
            registry.register(new DelegateTool(reviewSubagent));

            // ── 5. ApprovalGate ────────────────────────────────────────────
            ApprovalGate gate = new ApprovalGate();

            // ── 6. Agente con gate conectado ───────────────────────────────
            Agent rootAgent = new Agent(
                "IA-Principal",
                client,
                registry.getDefinitions(),
                comp,
                "",
                SYSTEM_PROMPT,
                /*
                 * Lambda de aprobación — corre en el HILO DEL AGENTE.
                 *
                 * 1. Imprime el prompt de aprobación via System.out
                 *    → StdoutPipe → tui.appendLine() → visible en viewport
                 * 2. Setea state = AWAITING_APPROVAL (volatile)
                 * 3. Bloquea en gate.waitForApproval() esperando que
                 *    el hilo principal llame gate.respond()
                 */
                (toolName, toolArgs) -> {
                    System.out.println(AnsiTui.YELLOW +
                        "[⚠️]  ¿Permitir ejecutar '" + toolName + "'? Presiona y o n" +
                        AnsiTui.RESET);
                    state = TuiState.AWAITING_APPROVAL;
                    tui.render();
                    boolean decision = gate.waitForApproval(toolName, toolArgs);
                    state = TuiState.RUNNING;
                    return decision;
                }
            );

            // ── 7. Render inicial ──────────────────────────────────────────
            tui.render();

            // ── 8. Modo raw: leer teclas individuales ──────────────────────
            /*
             * terminal.enterRawMode() pone el terminal en modo raw:
             * cada tecla se envía inmediatamente sin esperar Enter.
             * Sin raw mode, los chars se buferizan hasta Enter (modo "cooked").
             *
             * Lo restauramos al salir con terminal.setAttributes(original).
             */
            org.jline.terminal.Attributes originalAttrs = terminal.enterRawMode();
            NonBlockingReader nbReader = terminal.reader();

            boolean running = true;

            while (running) {
                /*
                 * read(50) bloquea hasta 50ms esperando una tecla.
                 * Si no hay tecla en 50ms, devuelve READ_EXPIRED (-2).
                 * Esto permite que el while compruebe `running` cada 50ms.
                 */
                int ch = nbReader.read(50);

                if (ch == NonBlockingReader.READ_EXPIRED) continue;
                if (ch == NonBlockingReader.EOF)          { running = false; break; }

                // ── Máquina de estados ─────────────────────────────────────
                switch (state) {

                    case IDLE -> handleIdleKey(ch, nbReader, tui, gate, registry, rootAgent);

                    case RUNNING -> {
                        // El agente está trabajando — ignorar input
                        // (podríamos mostrar un indicador de "cancelar")
                    }

                    case AWAITING_APPROVAL -> {
                        /*
                         * El agente está bloqueado esperando permiso.
                         * Una sola tecla (y/n) sin necesitar Enter.
                         */
                        if (ch == 'y' || ch == 'Y') {
                            System.out.println(AnsiTui.GREEN + "  ✅ Aprobado" + AnsiTui.RESET);
                            gate.respond(true);
                        } else if (ch == 'n' || ch == 'N' || ch == 3) {
                            System.out.println(AnsiTui.DIM + "  ⛔ Denegado" + AnsiTui.RESET);
                            gate.respond(false);
                        }
                        // Para y/n, state vuelve a RUNNING en la lambda del agente
                    }
                }

                if (ch == 4 && state == TuiState.IDLE) { // Ctrl-D solo en IDLE
                    running = false;
                }
            }

            // ── 9. Limpieza ────────────────────────────────────────────────
            terminal.setAttributes(originalAttrs); // restaurar modo cooked
            tui.exit();
            System.out.println(AnsiTui.DIM + "¡Hasta pronto!" + AnsiTui.RESET);

        } catch (Exception e) {
            log.error("Error fatal iniciando la aplicación", e);
        }
    }

    // ── Manejo de teclas en estado IDLE ───────────────────────────────────

    private static void handleIdleKey(
            int ch,
            NonBlockingReader nbReader,
            AnsiTui tui,
            ApprovalGate gate,
            ToolRegistry registry,
            Agent rootAgent) throws Exception {

        switch (ch) {
            case 4 -> { /* Ctrl-D manejado en el while */ }

            case 3 -> tui.clearInput(); // Ctrl-C limpia el input

            case 13, 10 -> { // Enter
                String input = tui.getAndClearInput();
                if (!input.isBlank()) {
                    if (input.startsWith("/")) {
                        handleCommand(input, registry, tui);
                    } else {
                        launchAgent(input, tui, rootAgent);
                    }
                }
            }

            case 127, 8 -> tui.backspace(); // Backspace / Delete

            case 27 -> handleEscape(nbReader, tui); // secuencias de escape

            default -> {
                if (ch >= 32 && ch < 127) {
                    tui.typeChar((char) ch);
                }
            }
        }
    }

    // ── Secuencias de escape (flechas, PgUp, PgDn) ────────────────────────

    private static void handleEscape(NonBlockingReader nbReader, AnsiTui tui)
            throws Exception {
        int ch2 = nbReader.read(50);
        if (ch2 != '[') return;

        int ch3 = nbReader.read(50);
        switch (ch3) {
            /*
             * Flechas arriba/abajo → scroll.
             * En Mac no hay teclas PgUp/PgDn físicas — las flechas
             * son la forma más natural de navegar el historial.
             */
            case 'A' -> tui.scrollUp();
            case 'B' -> tui.scrollDown();

            /*
             * Fn+↑ (PgUp) → ESC[5~
             * Fn+↓ (PgDn) → ESC[6~
             * También funcionan en iTerm2 con las teclas de función.
             */
            case '5' -> { nbReader.read(50); tui.scrollUp();   }
            case '6' -> { nbReader.read(50); tui.scrollDown(); }

            /*
             * Fn+← (Home) → ESC[H → ir al inicio del historial
             * Fn+→ (End)  → ESC[F → volver al final
             */
            case 'H' -> {
                int max = Integer.MAX_VALUE;
                tui.scrollUp(max);
            }
            case 'F' -> tui.scrollDown(Integer.MAX_VALUE);
        }
    }

    // ── Lanzar el agente en hilo separado ─────────────────────────────────

    private static void launchAgent(String input, AnsiTui tui, Agent rootAgent) {
        state = TuiState.RUNNING;
        tui.appendLine(AnsiTui.DIM + "─────────────────────────────────────" + AnsiTui.RESET);
        tui.appendLine(AnsiTui.GREEN + "❯ " + AnsiTui.WHITE + input + AnsiTui.RESET);

        Thread hiloAgente = new Thread(() -> {
            try {
                String respuesta = rootAgent.run(input);
                System.out.println(AnsiTui.GREEN + "IA > " + AnsiTui.RESET + respuesta);
            } catch (Exception e) {
                log.error("Error en el hilo del agente ejecutando input '{}'", input, e);
                System.out.println(AnsiTui.RED + "[Error] " + e.getMessage() + AnsiTui.RESET);
            } finally {
                state = TuiState.IDLE;
                tui.render();
            }
        });

        hiloAgente.setDaemon(true);
        hiloAgente.start();
    }

    // ── Comandos de barra ──────────────────────────────────────────────────

    private static void handleCommand(String input, ToolRegistry registry, AnsiTui tui) {
        String cmd = input.substring(1).split(" ", 2)[0].toLowerCase().trim();
        switch (cmd) {
            case "help" -> {
                tui.appendLine(AnsiTui.GREEN + "Comandos disponibles:" + AnsiTui.RESET);
                tui.appendLine(AnsiTui.DIM   + "  /help   — este menú"              + AnsiTui.RESET);
                tui.appendLine(AnsiTui.DIM   + "  /tools  — herramientas activas"   + AnsiTui.RESET);
                tui.appendLine(AnsiTui.DIM   + "  /clear  — limpiar pantalla"       + AnsiTui.RESET);
            }
            case "tools" -> {
                tui.appendLine(AnsiTui.GREEN + "Herramientas:" + AnsiTui.RESET);
                registry.getDefinitions().forEach(t ->
                    tui.appendLine(AnsiTui.DIM + "  · " + t.getName()
                        + AnsiTui.RESET + " — " + t.getDescription())
                );
            }
            case "clear" -> {
                // No hay clearViewport en tui — simplemente hacemos render
                // para que la pantalla se dibuje limpia con el buffer actual
                tui.render();
            }
            default -> tui.appendLine(AnsiTui.RED + "Comando desconocido: " + input + AnsiTui.RESET);
        }
    }
}