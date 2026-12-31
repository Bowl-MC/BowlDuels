package net.bowlmc.duels.player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Quien no puede tocar nada porque se esta guardando o devolviendo su estado. Suele durar un tick. Hilo principal.
 */
public final class Locks {
    private final Set<UUID> locked = new HashSet<>();

    public void lock(UUID player) {
        locked.add(player);
    }

    public void unlock(UUID player) {
        locked.remove(player);
    }

    public boolean isLocked(UUID player) {
        return locked.contains(player);
    }
}
