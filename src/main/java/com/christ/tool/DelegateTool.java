package com.christ.tool;

import org.jline.utils.Log;

import com.christ.subagent.Subagent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Actúa como un puente. Convierte un Subagente complejo en una simple Herramienta
 * que el Agente Principal puede invocar mediante una llamada JSON.
 */
public class DelegateTool implements Tool {
    
    private final Subagent subagent;
    // DECISIÓN: Instanciamos ObjectMapper una sola vez por herramienta (igual que en BashTool)
    private static final ObjectMapper mapper = new ObjectMapper();

    // Inyectamos el subagente en el constructor
    public DelegateTool(Subagent subagent) {
        this.subagent = subagent;
    }

    @Override
    public String getName() {
        // Dinámicamente crea el nombre. Ej: "delegate_research" o "delegate_codereview"
        return "delegate_" + subagent.getName();
    }

    @Override
    public String getDescription() {
        // DECISIÓN: Prompt imperativo integrado en la descripción de la herramienta
        return "DELEGA LA TAREA. " + subagent.getDescription() + 
               " Úsala siempre que necesites delegar trabajo a este especialista para no saturar tu memoria.";
    }

    @Override
    public String getParametersJsonSchema() {
        return """
        {
          "type": "object",
          "properties": {
            "task": { "type": "string", "description": "Instrucción detallada y explícita de lo que el subagente debe investigar o resolver." }
          },
          "required": ["task"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        try {
            // Aplicamos Jackson leyendo el árbol JSON nativamente
            JsonNode args = mapper.readTree(arguments);
            String task = args.get("task").asText();
            
            System.out.println("   \033[90m↳ Delegando la tarea al subagente: " + subagent.getName() + "...\033[0m");
            Log.debug("Delegando a subagente ' {} ", subagent.getName(), task);
            
            // ⚡ AQUÍ ESTÁ LA MAGIA: El hilo se bloquea hasta que el subagente termina su propio bucle
            String result = subagent.run(task);
            
            System.out.println("   \033[90m← Subagente " + subagent.getName() + " ha terminado.\033[0m");
            Log.debug("Subagente ' {}  devolvio {} caracteres ", subagent.getName(), result.length());

            return result;
            
        } catch (Exception e) {
            Log.error("Error delegando al siguiente '{}  con argumentos ' {} ",subagent.getName(), arguments, e);
            return "Error en la delegación: " + e.getMessage();
        }
    }
}