package com.christ.provider;

import java.util.List;

import com.christ.api.Message;
import com.christ.tool.Tool;
import com.fasterxml.jackson.databind.DeserializationFeature;
// Importaciones de Jackson
import com.fasterxml.jackson.databind.ObjectMapper;

public class MockProvider implements LlmClient {

    private final ObjectMapper mapper;
    private String model = "mock-model-offline"; 

    public MockProvider() {
        this.mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public Message chat(List<Message> history, List<Tool> tools) {
        System.out.println("   \033[1;35m[🧪 MockProvider: Simulando respuesta del LLM sin internet...]\033[0m");
        
        Message lastMessage = history.get(history.size() - 1);
        String userInput = lastMessage.content() != null ? lastMessage.content().toLowerCase() : "";

        String fakeJsonResponse;

        if (userInput.contains("suma") || userInput.contains("+")) {
            fakeJsonResponse = """
            {
              "role": "assistant",
              "content": null,
              "tool_calls": [
                {
                  "id": "call_mock_123",
                  "type": "function",
                  "function": {
                    "name": "sumar_numeros",
                    "arguments": "{\\"a\\":100,\\"b\\":200}"
                  }
                }
              ]
            }
            """;
        } 
        else if (lastMessage.toolCalls() == null && lastMessage.content() != null && userInput.contains("resultado")) {
             fakeJsonResponse = """
            {
              "role": "assistant",
              "content": "Como soy un Mock offline, finjo que he leído el resultado. ¡La herramienta funcionó perfecto!"
            }
            """;
        }
        else {
            fakeJsonResponse = """
            {
              "role": "assistant",
              "content": "Hola, soy el MockProvider. No estoy conectado a internet. Estoy simulando el modelo: %s"
            }
            """.formatted(this.model);
        }

        try {
            // Reemplazo de gson.fromJson a Jackson readValue
            return mapper.readValue(fakeJsonResponse, Message.class);
        } catch (Exception e) {
            throw new RuntimeException("Error parseando el JSON del Mock", e);
        }
    }

    @Override
    public String getModel() {
      return this.model; 
    }

    @Override
    public void setModel(String model) {
      this.model = model; 
    }
}