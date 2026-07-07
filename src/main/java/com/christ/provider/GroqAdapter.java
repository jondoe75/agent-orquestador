package com.christ.provider;



import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import com.christ.api.Message;
import com.christ.tool.Tool;
import com.fasterxml.jackson.databind.DeserializationFeature;
// Importaciones de Jackson
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class GroqAdapter implements LlmClient {

    private final String apiKey;
    private String model; 
    private final HttpClient httpClient;
    private final ObjectMapper mapper; // DECISIÓN: Nuestro nuevo motor JSON

    private static final String API_URL = "https://api.groq.com/openai/v1/chat/completions";

    public GroqAdapter(String apiKey, String model) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model;
        this.httpClient = HttpClient.newHttpClient();
        
        // Configuramos Jackson para que sea tolerante a fallos
        this.mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public String getModel() {
        return this.model;
    }

    @Override
    public void setModel(String model) {
        this.model = model; 
    }

    @Override
    public Message chat(List<Message> history, List<Tool> tools) {
        try {
            // Creamos la raíz del JSON usando Jackson ObjectNode
            ObjectNode requestBody = mapper.createObjectNode();
            requestBody.put("model", this.model); 
            
            // Convertimos la lista de historial a un árbol JSON
            requestBody.set("messages", mapper.valueToTree(history));

            if (tools != null && !tools.isEmpty()) {
                ArrayNode toolsArray = mapper.createArrayNode();
                for (Tool tool : tools) {
                    ObjectNode toolJson = mapper.createObjectNode();
                    toolJson.put("type", "function");
                    
                    ObjectNode functionJson = mapper.createObjectNode();
                    functionJson.put("name", tool.getName());
                    functionJson.put("description", tool.getDescription());
                    // Parseamos el string del schema a un JsonNode real
                    functionJson.set("parameters", mapper.readTree(tool.getParametersJsonSchema()));
                    
                    toolJson.set("function", functionJson);
                    toolsArray.add(toolJson);
                }
                requestBody.set("tools", toolsArray);
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Authorization", "Bearer " + this.apiKey)
                    .header("Content-Type", "application/json")
                    // Convertimos el ObjectNode a String
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(requestBody)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new RuntimeException("Error HTTP " + response.statusCode() + ": " + response.body());
            }

            // Navegamos por el árbol de respuesta usando Jackson (path/get)
            JsonNode root = mapper.readTree(response.body());
            JsonNode messageNode = root.path("choices").get(0).path("message");

            // Convertimos ese nodo específico a nuestro Record de Java
            return mapper.treeToValue(messageNode, Message.class);

        } catch (Exception e) {
            throw new RuntimeException("Fallo en la comunicación con el LLM", e);
        }
    }
}