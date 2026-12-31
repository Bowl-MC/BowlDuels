package net.bowlmc.duels.api;

import java.util.UUID;
import org.bukkit.Location;

/**
 * Lo que BowlDuels ofrece a otros plugins. Se pide con {@code Bukkit.getServicesManager().load(BowlDuelsApi.class)} y
 * se usa en el hilo principal.
 */
public interface BowlDuelsApi {
    /**
     * Si el jugador esta peleando un duelo, desde que aparece en la arena hasta que vuelve. Los golpes, totems y
     * objetos gastados mientras tanto no deberian contar para nada de fuera.
     */
    boolean inDuel(UUID player);

    /** Si ese sitio es del mundo de las arenas. */
    boolean isArena(Location where);
}
