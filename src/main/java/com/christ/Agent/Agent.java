package com.christ.Agent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.christ.api.Message;
import com.christ.compact.CompactionStrategy;
import com.christ.provider.LlmClient;
import com.christ.tool.Tool;

public class Agent {
    private static final Logger log = LoggerFactory.getLogger(Agent.class);
    private final String name;
    private final LlmClient client;
    private final List<Tool> tools;
    private final CompactionStrategy compactor;
    private final String logPrefix;
    private List<Message> messages = new ArrayList<>();

    /*
     * La puerta de permisos.
     *
     * BiPredicate<String, String> recibe (toolName, arguments)
     * y devuelve true si el usuario aprueba la ejecución.
     *
     * null = auto-aprobar. Así los subagentes no preguntan al usuario —
     * que apruebes la tool call delegate del agente padre cuenta como
     * aprobación implícita para todo lo que hace el subagente.
     */
    private final BiPredicate<String, String> confirm;

    /*
     * Constructor para subagentes: sin puerta de permisos (auto-aprueba).
     * Es el constructor original que ya usaban ResearchSubagent y CodeReviewSubagent.
     */
    public Agent(String name, LlmClient client, List<Tool> tools,
                 CompactionStrategy compactor, String logPrefix, String systemPrompt) {
        this(name, client, tools, compactor, logPrefix, systemPrompt, null);
    }

    /*
     * Constructor para el agente raíz: con puerta de permisos.
     * Main usa este constructor pasando el ApprovalGate.
     */
    public Agent(String name, LlmClient client, List<Tool> tools,
                 CompactionStrategy compactor, String logPrefix, String systemPrompt,
                 BiPredicate<String, String> confirm) {
        this.name      = name;
        this.client    = client;
        this.tools     = tools;
        this.compactor = compactor;
        this.logPrefix = logPrefix;
        this.confirm   = confirm;
        this.messages.add(Message.system(systemPrompt));
    }

    public String run(String task) {
        this.messages.add(Message.user(task));

        System.out.println(logPrefix + "\033[1;34m[🧠 Agente " + name + " iniciando bucle...]\033[0m");
        log.debug("{} — Mensajes en historial: {}", name, messages.size());

        try {
            int iteration = 0;
            while (true) {
                iteration++;
                System.out.println(logPrefix + "\033[1;34m[🔄 Iteración " + iteration + " del bucle]\033[0m");

                this.messages = compactor.compact(this.messages);
                log.debug("{} — Mensajes después de compactar: {}", name, messages.size());

                log.debug("{} — Enviando {} mensajes y {} herramientas al LLM...", name, messages.size(), tools.size());

                Message response = client.chat(this.messages, this.tools);
                log.debug("{} — Respuesta recibida del LLM", name);

                if (response == null) {
                    throw new RuntimeException("El LLM devolvió null");
                }

                this.messages.add(response);

                if (response.toolCalls() != null && !response.toolCalls().isEmpty()) {
                    System.out.println(logPrefix + "\033[1;33m   🛠️  El LLM quiere usar "
                        + response.toolCalls().size() + " herramienta(s)\033[0m");

                    for (Message.ToolCall call : response.toolCalls()) {
                        String fName = call.function().name();
                        String args  = call.function().arguments();

                        System.out.println(logPrefix + "\033[1;35m[⚙️ " + name + " quiere usar: " + fName + "]\033[0m");
                        log.debug("{} — Argumentos de '{}': {}", name, fName, args);

                        // ── Puerta de permisos ─────────────────────────────
                        /*
                         * El prompt "[⚠️]" y el feedback "✅/⛔" los imprime
                         * el lambda de confirm en Main.java — no aquí.
                         * Agent solo llama confirm.test() y actúa según el resultado.
                         */
                        if (confirm != null && !confirm.test(fName, args)) {
                            this.messages.add(Message.toolResult(
                                call.id(),
                                "Error: El usuario denegó el permiso para ejecutar " + fName
                            ));
                            continue;
                        }

                        // ── Ejecutar herramienta ───────────────────────────
                        String result = "Error: Herramienta no encontrada: " + fName;
                        for (Tool t : tools) {
                            if (t.getName().equals(fName)) {
                                result = t.execute(args);
                                break;
                            }
                        }

                        log.debug("{} — Resultado de '{}': {}", name, fName,
                            result.substring(0, Math.min(100, result.length())) + "...");

                        this.messages.add(Message.toolResult(call.id(), result));
                    }
                } else {
                    System.out.println(logPrefix + "\033[1;32m   ✅ Agente " + name
                        + " terminó después de " + iteration + " iteraciones\033[0m");

                    if (response.content() == null) {
                        throw new RuntimeException("El LLM devolvió respuesta sin contenido ni tool_calls");
                    }

                    return response.content();
                }
            }
        } catch (Exception e) {
            System.err.println(logPrefix + "\033[1;31m[❌ ERROR en agente " + name + "]\033[0m");
            log.error("{} — Error en el bucle del agente: {}", name, e.getMessage(), e);
            return "Error en agente " + name + ": " + e.getMessage();
        }
    }
}