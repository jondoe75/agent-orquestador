package com.christ.provider;

import java.util.List;

import com.christ.api.Message;
import com.christ.tool.Tool;

public interface LlmClient {
    // Fíjate que exige explícitamente recibir las 'tools'
    Message chat(List<Message> history, List<Tool> tools);
    
    String getModel();
    void setModel(String model);
}