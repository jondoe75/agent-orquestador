package com.christ.ui;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Intercepta System.out y envía cada línea al dispatcher de la UI.
 *
 * BUG ANTERIOR:
 * ─────────────
 * write(int b) hacía (char) b — convierte un byte a char asumiendo Latin-1.
 * Los emojis y caracteres UTF-8 son multi-byte (🧠 = 4 bytes).
 * Cada byte se convertía individualmente a char → texto corrupto.
 *
 * SOLUCIÓN:
 * ──────────
 * Acumular los bytes en un ByteArrayOutputStream.
 * Al detectar '\n', decodificar el buffer completo como UTF-8.
 * Así los bytes multi-byte se interpretan correctamente.
 */
public class StdoutPipe extends OutputStream {

    private final Consumer<String>      eventDispatcher;
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

    public StdoutPipe(Consumer<String> eventDispatcher) {
        this.eventDispatcher = eventDispatcher;
    }

    /**
     * Recibe un byte a la vez. Acumula en buffer y decodifica al llegar '\n'.
     */
    @Override
    public synchronized void write(int b) {
        if (b == '\n') {
            flush_line();
        } else if (b != '\r') {
            buffer.write(b);
        }
    }

    /**
     * Recibe un bloque de bytes. Más eficiente que write(int) byte a byte.
     * PrintStream usa este método internamente para String.
     */
    @Override
    public synchronized void write(byte[] b, int off, int len) {
        int start = off;
        for (int i = off; i < off + len; i++) {
            if (b[i] == '\n') {
                // Acumular los bytes hasta este punto
                if (i > start) {
                    buffer.write(b, start, i - start);
                }
                flush_line();
                start = i + 1;
            } else if (b[i] == '\r') {
                // Ignorar retornos de carro (Windows)
                if (i > start) {
                    buffer.write(b, start, i - start);
                }
                start = i + 1;
            }
        }
        // Bytes restantes sin '\n' — acumular para la siguiente llamada
        if (start < off + len) {
            buffer.write(b, start, (off + len) - start);
        }
    }

    /**
     * Decodifica el buffer acumulado como UTF-8 y lo envía al dispatcher.
     * UTF-8 es crítico: sin él los emojis (4 bytes) aparecen corruptos.
     */
    private void flush_line() {
        String linea = buffer.toString(StandardCharsets.UTF_8);
        buffer.reset();
        eventDispatcher.accept(linea);
    }

    /**
     * Instala el pipe reemplazando System.out.
     * Devuelve el PrintStream original para que la TUI dibuje sin ser interceptada.
     *
     * IMPORTANTE: el nuevo PrintStream se crea con StandardCharsets.UTF_8.
     * Sin esto, PrintStream usaría el encoding del sistema para convertir
     * String → bytes antes de llamar a write(), lo que puede corromper
     * los bytes multi-byte antes de que lleguen a nuestro write().
     */
    public static PrintStream install(Consumer<String> eventDispatcher) {
        PrintStream originalStdout = System.out;
        StdoutPipe pipe = new StdoutPipe(eventDispatcher);
        System.setOut(new PrintStream(pipe, true, StandardCharsets.UTF_8));
        return originalStdout;
    }
}