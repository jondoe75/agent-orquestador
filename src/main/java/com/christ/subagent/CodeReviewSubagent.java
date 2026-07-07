package com.christ.subagent;

import java.util.List;

import com.christ.Agent.Agent;
import com.christ.compact.CompactionStrategy;
import com.christ.provider.LlmClient;
import com.christ.tool.Tool;

/**
 * El especialista en calidad de código.
 */
public class CodeReviewSubagent implements Subagent {
    
    private final LlmClient client;
    private final List<Tool> reviewTools;
    private final CompactionStrategy compactor;

    public CodeReviewSubagent(LlmClient client, List<Tool> reviewTools, CompactionStrategy compactor) {
        this.client = client;
        this.reviewTools = reviewTools;
        this.compactor = compactor;
    }

    @Override
    public String getName() { return "codereview"; }

    @Override
    public String getDescription() { 
        return "Subagente especialista en auditoría, revisión de código y ejecución de linters. Úsalo para analizar calidad de software local."; 
    }

    @Override
    public String run(String task) {
        // DECISIÓN: Se eliminó el parámetro booleano 'true' (quiet) para que coincida con el constructor de 6 argumentos.
        Agent internalAgent = new Agent(
            "Reviewer-Sub", 
            client, 
            reviewTools, 
            compactor, 
            "  ↳ ", 
            "Eres un auditor de código senior. Revisa el código, ejecuta linters usando tus herramientas y devuelve un informe técnico sobre la calidad del mismo."
        );
        
        return internalAgent.run(task);
    }
}