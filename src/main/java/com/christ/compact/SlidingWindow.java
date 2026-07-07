package com.christ.compact;

import java.util.ArrayList;
import java.util.List;

import com.christ.api.Message;

public class SlidingWindow implements CompactionStrategy {
    
    private final int keepLast;

    public SlidingWindow(int keepLast) {
        this.keepLast = keepLast;
    }

    @Override
    public List<Message> compact(List<Message> messages) {
        // Si no hemos superado el umbral, no hacemos nada
        if (messages.size() <= keepLast) {
            return messages;
        }

        // 1. Regla Intocable: Guardamos el System Prompt
        Message systemPrompt = messages.get(0);
        
        // 2. Calculamos el "Safe Split Point" (Punto de Corte Seguro)
        int desiredSplit = messages.size() - (keepLast - 1);
        int safeSplit = desiredSplit;

        while (safeSplit < messages.size()) {
            Message msg = messages.get(safeSplit);
            // Si el mensaje es un inicio limpio (texto puro de usuario) o un tool_call de IA
            if ((msg.toolCalls() != null && !msg.toolCalls().isEmpty()) || 
                (msg.content() != null && !msg.content().isEmpty())) {
                break;
            }
            safeSplit++;
        }

        // 3. Ensamblamos la nueva lista recortada
        List<Message> compactada = new ArrayList<>();
        compactada.add(systemPrompt);
        compactada.addAll(messages.subList(safeSplit, messages.size()));

        return compactada;
    }
}