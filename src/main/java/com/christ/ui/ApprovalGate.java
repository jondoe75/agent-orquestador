package com.christ.ui;

import java.util.concurrent.SynchronousQueue;

/**
 * Canal de comunicación para la aprobación de herramientas.
 *
 * Diseño: una única SynchronousQueue para la respuesta.
 * La señalización de CUÁNDO el agente espera la hace el campo
 * volatile `mainState` en Main — no hace falta una segunda cola.
 *
 * Flujo:
 *   1. Agente imprime el prompt "[⚠️] ¿Permitir...?"
 *   2. Agente setea mainState = AWAITING_APPROVAL
 *   3. Agente llama waitForApproval() → blocks en responseQueue.take()
 *   4. Main ve mainState == AWAITING_APPROVAL, lee tecla y/n
 *   5. Main llama respond(true/false) → responseQueue.put()
 *   6. Agente se desbloquea con la decisión
 */
public class ApprovalGate {

    private final SynchronousQueue<Boolean> responseQueue = new SynchronousQueue<>();

    /** Llamado por el hilo del AGENTE. Bloquea hasta que Main responde. */
    public boolean waitForApproval(String toolName, String args) {
        try {
            return responseQueue.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Llamado por el hilo PRINCIPAL cuando el usuario pulsa y/n. */
    public void respond(boolean decision) {
        try {
            responseQueue.put(decision);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}