package net.bowlmc.duels.storage;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.domain.Movement;

/**
 * Como acaba un duelo. Se guarda entero o no se guarda.
 *
 * @param winner null si no gana nadie
 * @param results estado final de cada uno, solo si no es el de antes del duelo
 * @param untouched el duelo se dejo antes de tocar a los jugadores: no hay nada que devolverles
 */
public record Outcome(long duel, UUID winner, String reason, Map<UUID, byte[]> results, List<Prize> prizes,
        List<Movement> payments, boolean untouched) {
}
