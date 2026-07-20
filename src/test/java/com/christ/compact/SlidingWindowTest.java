package com.christ.compact;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.christ.api.Message;

class SlidingWindowTest {

    @Test
    void sizeMenorOIgualAKeepLast_noTocaNada() {
        SlidingWindow strategy = new SlidingWindow(5);
        List<Message> messages = List.of(
                Message.system("prompt"),
                Message.user("hola"),
                Message.assistant("¿en qué te ayudo?")
        );

        List<Message> result = strategy.compact(messages);

        // No solo el contenido: la MISMA referencia, confirma que no se creó
        // una copia innecesaria cuando no hace falta compactar.
        assertSame(messages, result);
    }

    @Test
    void sizeMayorAKeepLast_siempreConservaElSystemPromptPrimero() {
        SlidingWindow strategy = new SlidingWindow(2);
        Message systemPrompt = Message.system("eres un asistente útil");
        List<Message> messages = List.of(
                systemPrompt,
                Message.user("mensaje 1"),
                Message.user("mensaje 2"),
                Message.user("mensaje 3"),
                Message.user("mensaje 4")
        );

        List<Message> result = strategy.compact(messages);

        assertEquals(systemPrompt, result.get(0));
    }

    @Test
    void safeSplit_noCortaEnMedioDeUnMensajeVacio() {
        // keepLast=3 con 5 mensajes → desiredSplit apunta al índice 3 (mensajes.size() - (keepLast-1) = 5-2=3).
        // Ese mensaje lo dejamos "vacío" (sin content ni toolCalls) a propósito,
        // para forzar que el algoritmo lo salte y avance al índice 4.
        SlidingWindow strategy = new SlidingWindow(3);
        Message systemPrompt = Message.system("prompt");
        Message mensajeVacio = new Message("assistant", null, null, null, null);
        Message mensajeValido = Message.user("este sí debe aparecer en el resultado");

        List<Message> messages = List.of(
                systemPrompt,
                Message.user("relleno 1"),
                Message.user("relleno 2"),
                mensajeVacio,
                mensajeValido
        );

        List<Message> result = strategy.compact(messages);

        assertEquals(2, result.size(), "debe quedar [systemPrompt, mensajeValido], saltándose el vacío");
        assertEquals(systemPrompt, result.get(0));
        assertEquals(mensajeValido, result.get(1));
    }

    @Test
    void todosLosMensajesTrasSystemPromptEstanVacios_soloQuedaSystemPrompt() {
        SlidingWindow strategy = new SlidingWindow(2);
        Message systemPrompt = Message.system("prompt");
        Message vacio1 = new Message("assistant", null, null, null, null);
        Message vacio2 = new Message("assistant", "", null, null, null);
        Message vacio3 = new Message("assistant", null, null, null, null);

        List<Message> messages = List.of(systemPrompt, vacio1, vacio2, vacio3);

        List<Message> result = assertDoesNotThrow(() -> strategy.compact(messages));

        assertEquals(1, result.size());
        assertEquals(systemPrompt, result.get(0));
    }

    @Test
    void historialVacio_noLanzaExcepcion() {
        SlidingWindow strategy = new SlidingWindow(3);
        List<Message> messages = new ArrayList<>();

        List<Message> result = assertDoesNotThrow(() -> strategy.compact(messages));

        assertTrue(result.isEmpty());
    }
}