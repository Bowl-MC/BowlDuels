package net.bowlmc.duels.storage;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.bowlmc.duels.domain.Movement;

/**
 * Lo que quedo a medias al apagarse el servidor.
 *
 * @param duels duelos sin terminar
 * @param movements movimientos sin resolver, y los ya hechos de esos duelos
 * @param states ultimo duelo de cada jugador que aun no consta como devuelto
 */
public record Unfinished(long lastId, List<Long> duels, List<Movement> movements, Map<UUID, Long> states,
        Set<String> dirtyArenas) {
}
