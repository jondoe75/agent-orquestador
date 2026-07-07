package com.christ.compact;

import java.util.List;

import com.christ.api.Message;

/**
 * Contrato para cualquier algoritmo que intente reducir el tamaño 
 * del historial de la conversación para ahorrar tokens.
 */
public interface CompactionStrategy {
    List<Message> compact(List<Message> messages);
}