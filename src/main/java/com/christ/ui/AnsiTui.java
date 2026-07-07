package com.christ.ui;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/**
 * TUI completa gestionada con ANSI escape codes.
 *
 * Layout (de arriba a abajo):
 *   ┌─ BANNER_ROWS (8) ────────────────────────────┐
 *   │  ASCII art + subtítulo                        │
 *   ├─ SEPARATOR (1) ───────────────────────────────┤
 *   │  ─────────────────────────────────────────── │
 *   ├─ VIEWPORT (variable) ─────────────────────────┤
 *   │  historial de la conversación (scrollable)    │
 *   ├─ SEPARATOR (1) ───────────────────────────────┤
 *   │  ─────────────────────────────────────────── │
 *   ├─ INPUT BOX (3) ───────────────────────────────┤
 *   │  ╭───────────────────────────────────────╮   │
 *   │  │ ❯ texto del usuario_                  │   │
 *   │  ╰───────────────────────────────────────╯   │
 *   ├─ STATUS BAR (1) ──────────────────────────────┤
 *   │  enter: send · pgup/pgdn: scroll · ...        │
 *   └───────────────────────────────────────────────┘
 *
 * Técnica de renderizado:
 *   - Pantalla alternativa (\033[?1049h) para no contaminar el historial del terminal
 *   - Posicionamiento absoluto por fila (\033[R;CH) para evitar parpadeo
 *   - cursor oculto durante el renderizado (\033[?25l / \033[?25h)
 *   - synchronized en todos los métodos: llamado desde hilo agente Y hilo principal
 */
public class AnsiTui {

    // ── Colores (RGB true color) ───────────────────────────────────────────
    public static final String GREEN  = "\033[38;2;57;211;83m";
    public static final String DIM    = "\033[38;2;90;90;90m";
    public static final String WHITE  = "\033[38;2;204;204;204m";
    public static final String RED    = "\033[38;2;220;80;80m";
    public static final String YELLOW = "\033[38;2;220;180;50m";
    public static final String RESET  = "\033[0m";
    public static final String BOLD   = "\033[1m";

    // ── Caracteres de caja ─────────────────────────────────────────────────
    private static final String TL = "╭", TR = "╮";
    private static final String BL = "╰", BR = "╯";
    private static final String H  = "─", V  = "│";

    // ── Constantes de layout ───────────────────────────────────────────────
    private static final int BANNER_ROWS    = 8; // 6 arte + subtítulo + línea en blanco
    private static final int SEPARATOR_ROWS = 1;
    private static final int INPUT_BOX_ROWS = 3; // borde top + línea + borde bottom
    private static final int STATUS_ROWS    = 1;

    // ── Estado ─────────────────────────────────────────────────────────────
    private final PrintStream  out;
    private       int          width;
    private       int          height;
    private final List<String> lines        = new ArrayList<>();
    private       int          scrollOffset = 0; // 0 = al final (bottom)
    private final StringBuilder inputBuffer = new StringBuilder();

    public AnsiTui(PrintStream out, int width, int height) {
        this.out    = out;
        this.width  = width;
        this.height = height;
        out.print("\033[?1049h"); // pantalla alternativa
        out.print("\033[?25l");   // ocultar cursor
        out.flush();
    }

    // ── API pública ────────────────────────────────────────────────────────

    /** Añade una línea al viewport. Llamado desde StdoutPipe (hilo agente). */
    public synchronized void appendLine(String line) {
        lines.add(line);
        if (scrollOffset == 0) render();
    }

    public synchronized void typeChar(char c) {
        inputBuffer.append(c);
        renderInputLineOnly();
    }

    public synchronized void backspace() {
        if (inputBuffer.length() > 0) {
            inputBuffer.deleteCharAt(inputBuffer.length() - 1);
            renderInputLineOnly();
        }
    }

    public synchronized void clearInput() {
        inputBuffer.setLength(0);
        renderInputLineOnly();
    }

    public synchronized String getAndClearInput() {
        String text = inputBuffer.toString().trim();
        inputBuffer.setLength(0);
        return text;
    }

    public synchronized void scrollUp() {
        scrollUp(5);
    }

    public synchronized void scrollUp(int lines) {
        int max = Math.max(0, this.lines.size() - viewportHeight());
        scrollOffset = Math.min(scrollOffset + lines, max);
        renderViewportOnly();
    }

    public synchronized void scrollDown() {
        scrollDown(5);
    }

    public synchronized void scrollDown(int lines) {
        scrollOffset = Math.max(0, scrollOffset - lines);
        renderViewportOnly();
    }

    public synchronized void resize(int w, int h) {
        this.width  = w;
        this.height = h;
        render();
    }

    public void exit() {
        out.print("\033[?25h");   // restaurar cursor
        out.print("\033[?1049l"); // salir de pantalla alternativa
        out.flush();
    }

    // ── Renderizado completo ───────────────────────────────────────────────

    public synchronized void render() {
        StringBuilder f = new StringBuilder();
        f.append("\033[?25l");  // ocultar cursor
        f.append("\033[H");     // ir a fila 1, columna 1

        // 1. Banner (filas 1 a BANNER_ROWS)
        for (String line : bannerLines()) {
            f.append("\033[K")
             .append(GREEN).append(BOLD).append(line).append(RESET)
             .append("\n");
        }

        // 2. Separador
        f.append("\033[K").append(DIM).append(H.repeat(width)).append(RESET).append("\n");

        // 3. Viewport
        int vpH   = viewportHeight();
        int total = lines.size();
        int end   = total - scrollOffset;
        int start = Math.max(0, end - vpH);

        for (int i = 0; i < vpH; i++) {
            f.append("\033[K");
            int idx = start + i;
            if (idx >= 0 && idx < end && idx < total) {
                f.append(WHITE).append(lines.get(idx)).append(RESET);
            }
            f.append("\n");
        }

        // 4. Separador antes del input
        int sepRow = BANNER_ROWS + SEPARATOR_ROWS + vpH + 1;
        f.append(String.format("\033[%d;1H", sepRow));
        f.append("\033[K").append(DIM).append(H.repeat(width)).append(RESET);

        // 5. Input box (3 filas absolutas)
        int topRow    = sepRow + 1;
        int inputRow  = sepRow + 2;
        int bottomRow = sepRow + 3;

        f.append(String.format("\033[%d;1H", topRow));
        f.append("\033[K").append(GREEN)
         .append(TL).append(H.repeat(width - 2)).append(TR)
         .append(RESET);

        f.append(String.format("\033[%d;1H", inputRow));
        renderInputContent(f);

        f.append(String.format("\033[%d;1H", bottomRow));
        f.append("\033[K").append(GREEN)
         .append(BL).append(H.repeat(width - 2)).append(BR)
         .append(RESET);

        // 6. Status bar (última fila)
        f.append(String.format("\033[%d;1H", height));
        String status = "enter: send · pgup/pgdn: scroll · ctrl-d: exit";
        int pad = Math.max(0, (width - status.length()) / 2);
        f.append("\033[K").append(DIM)
         .append(" ".repeat(pad)).append(status)
         .append(RESET);

        // 7. Posicionar cursor en input
        f.append(String.format("\033[%d;%dH", inputRow, cursorCol()));
        f.append("\033[?25h"); // mostrar cursor
        out.print(f);
        out.flush();
    }

    // ── Renderizados parciales (más rápidos) ───────────────────────────────

    private void renderInputLineOnly() {
        int vpH      = viewportHeight();
        int inputRow = BANNER_ROWS + SEPARATOR_ROWS + vpH + 1 + 2; // sep + topBorder
        StringBuilder f = new StringBuilder();
        f.append("\033[?25l");
        f.append(String.format("\033[%d;1H", inputRow));
        renderInputContent(f);
        f.append(String.format("\033[%d;%dH", inputRow, cursorCol()));
        f.append("\033[?25h");
        out.print(f);
        out.flush();
    }

    private void renderViewportOnly() {
        int vpStartRow = BANNER_ROWS + SEPARATOR_ROWS + 1;
        int vpH        = viewportHeight();
        int total      = lines.size();
        int end        = total - scrollOffset;
        int start      = Math.max(0, end - vpH);

        StringBuilder f = new StringBuilder();
        f.append("\033[?25l");
        for (int i = 0; i < vpH; i++) {
            f.append(String.format("\033[%d;1H", vpStartRow + i));
            f.append("\033[K");
            int idx = start + i;
            if (idx >= 0 && idx < end && idx < total) {
                f.append(WHITE).append(lines.get(idx)).append(RESET);
            }
        }
        int vpH2     = viewportHeight();
        int inputRow = BANNER_ROWS + SEPARATOR_ROWS + vpH2 + 1 + 2;
        f.append(String.format("\033[%d;%dH", inputRow, cursorCol()));
        f.append("\033[?25h");
        out.print(f);
        out.flush();
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private void renderInputContent(StringBuilder f) {
        int innerWidth = width - 6; // │ ❯ {texto} │
        String text = inputBuffer.toString();
        if (text.length() > innerWidth) {
            text = text.substring(text.length() - innerWidth);
        }
        String padded = text + " ".repeat(Math.max(0, innerWidth - text.length()));
        f.append("\033[K")
         .append(GREEN).append(V).append(RESET)
         .append(" ❯ ")
         .append(WHITE).append(padded).append(RESET)
         .append(" ")
         .append(GREEN).append(V).append(RESET);
    }

    private int viewportHeight() {
        return Math.max(1,
            height - BANNER_ROWS - SEPARATOR_ROWS - SEPARATOR_ROWS - INPUT_BOX_ROWS - STATUS_ROWS);
    }

    /** Columna del cursor dentro de la línea de input (1-based) */
    private int cursorCol() {
        // "│ ❯ " = 4 chars → texto empieza en col 5
        int col = 5 + inputBuffer.length();
        return Math.min(col, width - 2);
    }

    // ── Banner ─────────────────────────────────────────────────────────────

    private String[] bannerLines() {
        return new String[]{
            " ██████╗██╗  ██╗██████╗ ██╗███████╗████████╗██╗ █████╗ ███╗  ██╗",
            "██╔════╝██║  ██║██╔══██╗██║██╔════╝╚══██╔══╝██║██╔══██╗████╗ ██║",
            "██║     ███████║██████╔╝██║███████╗   ██║   ██║███████║██╔██╗ ██║",
            "██║     ██╔══██║██╔══██╗██║╚════██║   ██║   ██║██╔══██║██║╚████║",
            "╚██████╗██║  ██║██║  ██║██║███████║   ██║   ██║██║  ██║██║ ╚███║",
            " ╚═════╝╚═╝  ╚═╝╚═╝  ╚═╝╚═╝╚══════╝   ╚═╝   ╚═╝╚═╝  ╚═╝╚═╝  ╚══╝",
            "         build your own coding agent",
            "  type a message · /help for commands · ctrl-d to exit",
        };
    }
}