package com.christ.tool;

public interface Tool {
    String getName();
    
    String getDescription(); // <-- ¡Asegúrate de que esté escrito exactamente así aquí!
    
    String getParametersJsonSchema();
    
    String execute(String arguments);
}