package com.christ.tool;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Patrón Registry: Centraliza el conocimiento de qué herramientas existen
 * y cómo despachar su ejecución.
 */
public class ToolRegistry {
    
    // Usamos un mapa para búsquedas instantáneas por nombre (O(1))
    private final Map<String, Tool> tools = new HashMap<>();

    public void register(Tool tool) {
        tools.put(tool.getName(), tool);
    }

    /**
     * Devuelve las herramientas ORDENADAS ALFABÉTICAMENTE.
     * Esto es crucial para mantener intacto el Prompt Cache del LLM.
     */
    public List<Tool> getDefinitions() {
        List<Tool> list = new ArrayList<>(tools.values());
        list.sort(Comparator.comparing(Tool::getName));
        return list;
    }

    /**
     * Se encarga de buscar y ejecutar la herramienta.
     * Main ya no necesita saber cómo se hace esto.
     */
    public String execute(String name, String arguments) {
        Tool tool = tools.get(name);
        
        if (tool == null) {
            return "Error: Herramienta '" + name + "' no encontrada en el registro.";
        }
        
        try {
            return tool.execute(arguments);
        } catch (Exception e) {
            return "Error interno ejecutando " + name + ": " + e.getMessage();
        }
    }
}