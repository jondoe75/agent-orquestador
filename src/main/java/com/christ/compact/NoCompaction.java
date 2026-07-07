package com.christ.compact;

import java.util.List;

import com.christ.api.Message;

/**
 * La estrategia nula. No hace nada.
 * Útil para tener una línea base y evitar comprobaciones de "if (compactor != null)" 
 * en el bucle principal.
 */
public class NoCompaction implements CompactionStrategy {
    @Override
    public List<Message> compact(List<Message> messages) {
        return messages; // Devuelve la lista exacta sin tocar un solo byte
    }
}