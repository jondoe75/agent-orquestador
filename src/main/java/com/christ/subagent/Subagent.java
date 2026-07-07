package com.christ.subagent;

public interface Subagent {
    String getName();
    String getDescription();
    
    /**
     * Ejecuta la tarea delegada y devuelve el resultado final
     * como un String que será leído por el agente principal.
     */
    String run(String task);
}