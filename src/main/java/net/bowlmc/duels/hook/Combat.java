package net.bowlmc.duels.hook;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.entity.Player;

/** Quien esta en combate: lo que diga PvPManager o un golpe entre jugadores hace menos de {@code window}. */
public final class Combat {
    private final Predicate<Player> pvpManager;
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private long window;

    public Combat(Predicate<Player> pvpManager, long windowMillis) {
        this.pvpManager = pvpManager;
        this.window = windowMillis;
    }

    public void setWindow(long windowMillis) {
        this.window = windowMillis;
    }

    public void hit(Player player, long now) {
        lastHit.put(player.getUniqueId(), now);
    }

    public boolean test(Player player, long now) {
        Long at = lastHit.get(player.getUniqueId());
        return at != null && now - at < window || pvpManager.test(player);
    }

    public void purge(long now) {
        lastHit.values().removeIf(at -> now - at >= window);
    }
}
