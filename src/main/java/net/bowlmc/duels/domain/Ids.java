package net.bowlmc.duels.domain;

import java.util.function.LongSupplier;

/**
 * Numeros que siempre crecen, tambien si se borra la base de datos: el jugador guarda el del ultimo duelo devuelto y
 * uno menor pareceria ya devuelto.
 */
public final class Ids {
    private final LongSupplier clock;
    private long last;

    public Ids(LongSupplier clock, long last) {
        this.clock = clock;
        this.last = last;
    }

    public long next() {
        last = Math.max(last + 1, clock.getAsLong());
        return last;
    }
}
