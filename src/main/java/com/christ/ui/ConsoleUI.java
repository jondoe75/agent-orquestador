package com.christ.ui;

import java.io.IOException;

import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

public class ConsoleUI {

    private LineReader lineReader;

    public ConsoleUI() {
        try {
            // 1. Intentamos construir una terminal que soporte "Raw Mode"
            Terminal terminal = TerminalBuilder.builder()
                    .system(true)
                    .build();

            // 2. Construimos el lector (el equivalente a "readline" en el post de Martín)
            this.lineReader = LineReaderBuilder.builder()
                    .terminal(terminal)
                    .option(LineReader.Option.HISTORY_IGNORE_DUPS, true)
                    .option(LineReader.Option.HISTORY_IGNORE_SPACE, true)
                    .build();

        } catch (IOException e) {
            System.err.println("Advertencia: No se pudo iniciar la terminal avanzada. Cayendo a modo seguro.");
        }
    }

    /**
     * Reemplaza a scanner.nextLine(). 
     * Soporta flechas direccionales, Ctrl+C y guarda historial en memoria.
     */
    public String leerEntrada(String prompt) {
        if (lineReader == null) {
            return null; // Fallback de seguridad
        }

        try {
            // JLine dibuja el prompt y captura toda la edición de línea del usuario
            return lineReader.readLine(prompt);
            
        } catch (UserInterruptException e) {
            // El usuario presionó Ctrl+C para cancelar la línea actual
            return "";
        } catch (EndOfFileException e) {
            // El usuario presionó Ctrl+D para salir del programa
            return "salir";
        }
    }
}
