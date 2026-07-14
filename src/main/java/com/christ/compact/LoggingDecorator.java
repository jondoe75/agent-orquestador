package com.christ.compact;

import java.util.List;

import org.jline.utils.Log;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.christ.api.Message;

public class LoggingDecorator implements CompactionStrategy {

    private static final Logger log = LoggerFactory.getLogger(LoggingDecorator.class);
    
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
            Log.info("Decorador memoria: {} -> messages (redution: {}",
                + tamanoAntes, tamanoDespues, tamanoAntes - tamanoDespues);
        }else {
            log.debug("No es necesario compactar, el tamaño se mantiene: {}", tamanoAntes);
        }

        return result;
    }
}
