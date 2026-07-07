package com.christ.tool;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class WebFetchTool implements Tool {

    private final HttpClient client;
    private static final ObjectMapper mapper = new ObjectMapper();

    public WebFetchTool() {
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)) 
                .build();
    }

    @Override
    public String getName() {
        return "web_fetch";
    }

    @Override
    public String getDescription() {
        return "Descarga y lee el código HTML o texto plano de una URL en internet. Úsala para buscar información actual en la web.";
    }

    @Override
    public String getParametersJsonSchema() {
        return """
        {
          "type": "object",
          "properties": {
            "url": { "type": "string", "description": "La URL completa a leer, empezando por http:// o https://" }
          },
          "required": ["url"]
        }
        """;
    }

    @Override
    public String execute(String arguments) {
        System.out.println("   \033[90m[🌐 Navegando por internet...]\033[0m");
        try {
            // Jackson readTree
            JsonNode args = mapper.readTree(arguments);
            // asText() en lugar de getAsString()
            String url = args.get("url").asText();
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build();
                    
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            
            String body = response.body();
            if (body.length() > 2000) {
                return body.substring(0, 2000) + "... [Contenido truncado]";
            }
            return body;
            
        } catch (Exception e) {
            return "Error al leer la URL: " + e.getMessage();
        }
    }
}