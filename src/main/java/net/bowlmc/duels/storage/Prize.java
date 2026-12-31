package net.bowlmc.duels.storage;

import java.util.UUID;

/** Un objeto pendiente de recoger, escrito como bytes. */
public record Prize(long id, long duel, UUID player, byte[] item) {
}
