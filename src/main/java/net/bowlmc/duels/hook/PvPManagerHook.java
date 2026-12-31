package net.bowlmc.duels.hook;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/**
 * PvPManager, por reflexion para no depender de su jar al compilar. Dentro de un duelo no puede marcar combate: al
 * desconectarse mataria al jugador y soltaria sus cosas.
 */
public final class PvPManagerHook {
    private static final String EVENTS = "me.chancesd.pvpmanager.event.";

    private final Plugin pvp;
    private final Logger logger;
    private boolean broken;

    /** @param pvp null si no esta */
    public PvPManagerHook(Plugin pvp, Logger logger) {
        this.pvp = pvp;
        this.logger = logger;
        this.broken = pvp == null;
    }

    public boolean inCombat(Player p) {
        return ask(p, "isInCombat", false);
    }

    /** False si se ha quitado el PvP: PvPManager anularia todos los golpes del duelo. */
    public boolean pvpEnabled(Player p) {
        return ask(p, "hasPvPEnabled", true);
    }

    private boolean ask(Player p, String question, boolean otherwise) {
        if (broken || !pvp.isEnabled()) {
            return otherwise;
        }
        try {
            Object players = pvp.getClass().getMethod("getPlayerManager").invoke(pvp);
            Object combatPlayer = players.getClass().getMethod("get", Player.class).invoke(players, p);
            return combatPlayer == null ? otherwise
                    : (Boolean) combatPlayer.getClass().getMethod(question).invoke(combatPlayer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            logger.log(Level.WARNING, "No se pudo preguntar a PvPManager; se usa solo el combate propio: " + e);
            return otherwise;
        }
    }

    /** Anula sus avisos de combate y de desconexion para quien cumpla {@code inDuel}. */
    public void silence(Plugin plugin, Predicate<UUID> inDuel) {
        if (pvp == null) {
            return;
        }
        for (String name : List.of("PlayerTagEvent", "PlayerCombatLogEvent")) {
            try {
                Class<? extends Event> type = Class.forName(EVENTS + name, true, pvp.getClass().getClassLoader())
                        .asSubclass(Event.class);
                Method player = type.getMethod("getPlayer");
                plugin.getServer().getPluginManager().registerEvent(type, new Listener() { },
                        EventPriority.HIGHEST, (l, e) -> cancel(type, player, e, inDuel), plugin);
            } catch (ReflectiveOperationException | LinkageError e) {
                logger.warning("PvPManager ha cambiado (" + name + "): en un duelo marcara combate. Sin eso, quien se"
                        + " desconecte en la arena puede morir. Hay que actualizar el plugin.");
            }
        }
    }

    private void cancel(Class<?> type, Method player, Event e, Predicate<UUID> inDuel) {
        try {
            if (type.isInstance(e) && inDuel.test(((Player) player.invoke(e)).getUniqueId())) {
                ((Cancellable) e).setCancelled(true);
            }
        } catch (ReflectiveOperationException ex) {
            logger.log(Level.WARNING, "No se pudo anular el combate de PvPManager", ex);
        }
    }
}
