package net.bowlmc.duels.domain;

import java.util.UUID;

/**
 * Un movimiento de coins del libro.
 *
 * @param amount negativo si se le quitan, positivo si se le dan
 * @param before saldo que tenia justo antes de intentarlo
 */
public record Movement(long id, long duel, UUID player, String name, long amount, long before, State state) {
    /** VOID: no llego a hacerse y no se va a hacer. */
    public enum State { QUEUED, TRYING, DONE, VOID }

    public static Movement of(long id, long duel, UUID player, String name, long amount) {
        return new Movement(id, duel, player, name, amount, 0, State.QUEUED);
    }

    public Movement with(State newState) {
        return new Movement(id, duel, player, name, amount, before, newState);
    }

    public Movement trying(long balance) {
        return new Movement(id, duel, player, name, amount, balance, State.TRYING);
    }

    public boolean takes() {
        return amount < 0;
    }

    /**
     * Que hacer con este movimiento al arrancar tras una caida. Un cobro que no se hizo se olvida; un pago que no se
     * hizo vuelve a la cola. Si se corto mientras se intentaba, lo dice el saldo: la economia guarda por su cuenta.
     */
    public Movement recover(long balance) {
        if (state != State.QUEUED && state != State.TRYING) {
            return this;
        }
        boolean done = state == State.TRYING
                && (takes() ? balance <= before + amount : balance >= before + amount);
        return with(done ? State.DONE : takes() ? State.VOID : State.QUEUED);
    }
}
