package com.christ.tool;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.christ.compact.LoggingDecorator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class CalculadoraTool implements Tool {

    private static final Logger log = LoggerFactory.getLogger(LoggingDecorator.class);

    // DECISIÓN: Instanciamos el mapper una sola vez por herramienta para mejorar el rendimiento.
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String getName() {
        return "sumar_numeros";
    }

    @Override
    public String getDescription() {
        return "Suma dos números con precisión. Úsala SIEMPRE que te pidan realizar una suma matemática.";
    }

    @Override
    public String getParametersJsonSchema() {
        return """
        {
          "type": "object",
          "properties": {
            "a": { "type": "number", "description": "El primer número a sumar" },
            "b": { "type": "number", "description": "El segundo número a sumar" }
          },
          "required": ["a", "b"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        System.out.println("   \033[90m[⚡ Ejecutando código Java nativo...]\033[0m");
        
        try {
            // Leemos el String JSON a un JsonNode de Jackson
            JsonNode args = mapper.readTree(arguments);
            
            // Extraemos los valores (asDouble() en lugar de getAsDouble())
            double a = args.get("a").asDouble();
            double b = args.get("b").asDouble();
            
            double resultado = a + b;
            log.debug("Sumar_numeros: {} + {} = {} ", a,  b, resultado);
            return String.valueOf(resultado);
            
        } catch (Exception e) {
            log.error("Error al ejecutar sumar_numeros con argumentos '{}'", arguments, e);
            return "Error al leer argumentos JSON: " + e.getMessage();
        }
    }
}