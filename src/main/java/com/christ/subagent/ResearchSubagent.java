package com.christ.subagent;

import java.util.List;

import com.christ.Agent.Agent;
import com.christ.compact.CompactionStrategy;
import com.christ.provider.LlmClient;
import com.christ.tool.Tool;

public class ResearchSubagent implements Subagent {
    
    private final LlmClient client;
    private final List<Tool> readOnlyTools;
    private final CompactionStrategy compactor;

    public ResearchSubagent(LlmClient client, List<Tool> readOnlyTools, CompactionStrategy compactor) {
        this.client = client;
        this.readOnlyTools = readOnlyTools;
        this.compactor = compactor;
    }

    @Override
    public String getName() { return "research"; }

    @Override
    public String getDescription() { 
        return "Subagente experto en buscar, leer y sintetizar información. Dedicado a tareas de investigación profunda."; 
    }

    @Override
    public String run(String task) {
        // DECISIÓN: Instanciamos el Agente usando el nuevo constructor simplificado.
        // Ya no le pasamos 'quiet' ni 'approvalCallback' porque ahora 
        // es un motor silencioso y de auto-aprobación por defecto.
        Agent internalAgent = new Agent(
            "Research-Sub", 
            client, 
            readOnlyTools, 
            compactor, 
            "  ↳ ", 
            "Eres un agente de investigación. Lee todo lo necesario y devuelve SOLO UN RESUMEN DIRECTO y definitivo sobre lo que descubriste."
        );
        
        return internalAgent.run(task);
    }
}