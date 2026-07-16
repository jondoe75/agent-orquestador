package com.christ.tool;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Importaciones correctas de Jackson
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class LeerArchivoTool implements Tool {

    private static final Logger log = LoggerFactory.getLogger(LeerArchivoTool.class);

    // DECISIÓN: Instanciamos ObjectMapper una sola vez por herramienta
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String getName() {
        return "leer_archivo";
    }

    @Override
    public String getDescription() {
        return "Lee el contenido de un archivo de texto en la ruta especificada. Úsala SIEMPRE que el usuario te pida leer, resumir o extraer información de un archivo local.";
    }

    @Override
    public String getParametersJsonSchema() {
        // Le pedimos a la IA que nos mande un JSON con la "ruta" del archivo
        return """
        {
          "type": "object",
          "properties": {
            "ruta": { "type": "string", "description": "La ruta absoluta o relativa del archivo a leer" }
          },
          "required": ["ruta"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        // Añadimos colores grises para mantener la estética TUI de tu orquestador
        System.out.println("   \033[90m[⚡ Ejecutando código Java nativo (Leyendo disco)...]\033[0m");
        
        try {
            // Aplicamos Jackson leyendo el árbol JSON nativamente
            JsonNode args = mapper.readTree(arguments);
            String rutaStr = args.get("ruta").asText(); // asText() en lugar de getAsString()
            
            Path ruta = Paths.get(rutaStr);
            
            // Leemos el archivo completo
            String contenido = Files.readString(ruta);
            log.debug("leer_archivo: '{}' leído correctamente ({} caracteres)", rutaStr, contenido.length());
            return contenido;

        } catch (Exception e) {
            // Si el archivo no existe, no rompemos el programa.
            // Le devolvemos el error a la IA para que ella te avise.
            log.error("Error al leer el archivo con argumentos '{}'", arguments, e);
            return "Error al leer el archivo: " + e.getMessage();
        }
    }
}