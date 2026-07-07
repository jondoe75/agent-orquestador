package com.christ.ui;

public class Spinner {
    // Los clásicos caracteres braille que giran
    private static final char[] FRAMES = {'⠋', '⠙', '⠹', '⠸', '⠼', '⠴', '⠦', '⠧', '⠇', '⠏'};
    
    // Volatile asegura que el hilo principal pueda detener el hilo secundario al instante
    private volatile boolean isRunning = false;
    private Thread spinnerThread;
    
    public void start(String label) {
        if (isRunning) return;
        isRunning = true;
        
        spinnerThread = new Thread(() -> {
            int i = 0;
            while (isRunning) {
                // \r vuelve al inicio de la línea. \033[K borra el resto de la línea.
                System.out.print("\r\033[K\033[1;36m" + FRAMES[i] + "\033[0m " + label);
                i = (i + 1) % FRAMES.length;
                try {
                    Thread.sleep(80); // 80ms entre cada frame, igual que en Go
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        
        spinnerThread.setDaemon(true); // Para que no bloquee el cierre del programa si falla algo
        spinnerThread.start();
    }
    
    public void stop() {
        isRunning = false;
        if (spinnerThread != null) {
            try {
                spinnerThread.join(); // Bloqueamos hasta que el hilo termine de limpiar (Regla de Martín)
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // Limpiamos la línea final una vez que el spinner se detiene
        System.out.print("\r\033[K");
    }
}