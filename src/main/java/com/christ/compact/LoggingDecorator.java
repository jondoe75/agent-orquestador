package com.christ.compact;

import java.util.List;

import com.christ.api.Message;

public class LoggingDecorator implements CompactionStrategy {
    
    // Contiene una referencia a la estrategia VERDADERA que queremos decorar
    private final CompactionStrategy innerStrategy;

    public LoggingDecorator(CompactionStrategy innerStrategy) {
        this.innerStrategy = innerStrategy;
    }

    @Override
    public List<Message> compact(List<Message> messages) {
        int tamanoAntes = messages.size();
        
        // 1. Delega el trabajo pesado a la estrategia interna (SlidingWindow, por ejemplo)
        List<Message> result = innerStrategy.compact(messages);
        
        int tamanoDespues = result.size();

        // 2. Añade la funcionalidad extra (el "adorno" del log)
        if (tamanoAntes != tamanoDespues) {
            System.out.println("\n   \033[90m[🧹 Decorador: Memoria compactada de " 
                + tamanoAntes + " a " + tamanoDespues + " mensajes]\033[0m");
        }

        return result;
    }
}
