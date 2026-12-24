package me.ymid.rutea.app.application;

import java.util.concurrent.Callable;

/**
 * Un plan ocupa casi todos los núcleos, así que se calcula uno a la vez y espera uno solo: el más nuevo. Quien explora
 * el mapa ya no espera la selección anterior, de modo que una petición nueva releva a la que no ha empezado y el
 * trabajo nunca se acumula.
 */
public final class PlanningGate {

    /** Otra petición más nueva tomó el turno antes de que esta empezara. */
    public static final class SupersededException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        SupersededException() {
            super("llegó una petición más nueva antes de empezar a planificar esta; vuelve a pedirla");
        }
    }

    private boolean busy;
    private Object waiting;

    <T> T run(Callable<T> plan) throws Exception {
        enter();
        try {
            return plan.call();
        } finally {
            leave();
        }
    }

    private synchronized void enter() throws InterruptedException {
        if (busy) {
            Object ticket = new Object();
            waiting = ticket;
            notifyAll();
            while (busy && waiting == ticket) {
                wait();
            }
            if (waiting != ticket) {
                throw new SupersededException();
            }
            waiting = null;
        }
        busy = true;
    }

    private synchronized void leave() {
        busy = false;
        notifyAll();
    }
}
