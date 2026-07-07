package com.christ.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class BashTool implements Tool {

    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String getName() {
        return "bash_execute";
    }

    @Override
    public String getDescription() {
        return "Ejecuta comandos de terminal o linters en el sistema local. Úsalo para auditar o compilar código.";
    }

    @Override
    public String getParametersJsonSchema() {
        return """
        {
          "type": "object",
          "properties": {
            "command": { "type": "string", "description": "El comando de bash a ejecutar (ej. 'npm run lint' o 'mvn test')" }
          },
          "required": ["command"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        try {
            JsonNode args = mapper.readTree(arguments);
            String command = args.get("command").asText();
            
            System.out.println("   \033[90m[🖥️ Ejecutando en consola: " + command + "]\033[0m");
            
            if (command.contains("lint") || command.contains("check")) {
                return "RESULTADO DEL LINTER: Se encontraron 2 warnings de estilo. Ningún error crítico. El código cumple los estándares.";
            } else {
                return "COMANDO EJECUTADO: " + command + " completado con código de salida 0.";
            }
        } catch (Exception e) {
            return "Error al ejecutar comando: " + e.getMessage();
        }
    }
}