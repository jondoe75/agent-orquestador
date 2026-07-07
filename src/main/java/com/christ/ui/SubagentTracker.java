package com.christ.ui;

import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Actúa como un "Tablón de anuncios" global y Thread-Safe (seguro para hilos).
 * La IA escribe aquí, y la TUI visual lee de aquí para dibujar el estado en tiempo real.
 */
public class SubagentTracker {
    
    // Usamos ConcurrentHashMap para evitar bloqueos si la UI lee al mismo tiempo que la IA escribe
    private static final ConcurrentHashMap<String, Integer> activeSubagents = new ConcurrentHashMap<>();

    /**
     * Registra que un subagente ha comenzado a trabajar.
     */
    public static void begin(String name) {
        activeSubagents.merge(name, 1, Integer::sum);
    }

    /**
     * Registra que el subagente ha terminado su tarea.
     */
    public static void end(String name) {
        activeSubagents.computeIfPresent(name, (k, count) -> count > 1 ? count - 1 : null);
    }

    /**
     * Genera la cadena de texto para la línea de estado de la TUI.
     * Ejemplo de salida: " · research · codereview" o "" (vacío si no hay nada).
     */
    public static String getActiveString() {
        if (activeSubagents.isEmpty()) {
            return "";
        }
        return activeSubagents.keySet().stream()
                .map(name -> " · " + name)
                .collect(Collectors.joining());
    }
    
    // Verifica si hay algún subagente corriendo actualmente
    public static boolean hasActive() {
        return !activeSubagents.isEmpty();
    }
}