package com.christ.api;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;  // ← AGREGA ESTE IMPORT
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)  // ← AGREGA ESTA ANOTACIÓN
public record Message(
    String role,
    String content,
    String name,
    @JsonProperty("tool_call_id") String toolCallId,
    @JsonProperty("tool_calls") List<ToolCall> toolCalls
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)  // ← AGREGA AQUÍ TAMBIÉN
    public record ToolCall(String id, String type, FunctionCall function) {}
    
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)  // ← Y AQUÍ
    public record FunctionCall(String name, String arguments) {}

    // --- Métodos de fábrica (Factory Methods) para simplificar la creación ---

    public static Message system(String content) {
        return new Message("system", content, null, null, null);
    }

    public static Message user(String content) {
        return new Message("user", content, null, null, null);
    }

    public static Message assistant(String content) {
        return new Message("assistant", content, null, null, null);
    }

    public static Message toolResult(String toolCallId, String result) {
        return new Message("tool", result, null, toolCallId, null);
    }
}