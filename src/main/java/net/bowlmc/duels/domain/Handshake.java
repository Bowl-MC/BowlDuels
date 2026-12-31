package net.bowlmc.duels.domain;

/** Confirmaciones de los dos lados (0 y 1): cualquier cambio las anula y bloquea el boton un momento. */
public final class Handshake {
    public enum Result { READY, UNREADY, LOCKED }

    private final long lockMillis;
    private final long countdownMillis;
    private final boolean[] ready = new boolean[2];
    private long lockedUntil;
    private long bothSince = -1;

    public Handshake(long lockMillis, long countdownMillis) {
        this.lockMillis = lockMillis;
        this.countdownMillis = countdownMillis;
    }

    public void changed(long now) {
        reset();
        lockedUntil = now + lockMillis;
    }

    public void reset() {
        ready[0] = false;
        ready[1] = false;
        bothSince = -1;
    }

    /** Pulsar el boton: confirma o retira la confirmacion. */
    public Result press(int side, long now) {
        if (ready[side]) {
            ready[side] = false;
            bothSince = -1;
            return Result.UNREADY;
        }
        if (lockedSeconds(now) > 0) {
            return Result.LOCKED;
        }
        ready[side] = true;
        if (ready[0] && ready[1]) {
            bothSince = now;
        }
        return Result.READY;
    }

    public boolean ready(int side) {
        return ready[side];
    }

    public int lockedSeconds(long now) {
        return seconds(lockedUntil - now);
    }

    /** Segundos que faltan para que empiece el duelo, o -1 si no han confirmado los dos. */
    public int countdown(long now) {
        return bothSince < 0 ? -1 : seconds(bothSince + countdownMillis - now);
    }

    public boolean due(long now) {
        return bothSince >= 0 && now - bothSince >= countdownMillis;
    }

    private static int seconds(long millis) {
        return (int) Math.max(0, (millis + 999) / 1000);
    }
}
