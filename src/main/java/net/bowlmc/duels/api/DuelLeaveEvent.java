package net.bowlmc.duels.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * El jugador ha dejado de estar en un duelo y ya tiene lo suyo. Tambien llega al entrar al servidor, si el duelo acabo
 * mientras estaba fuera. Para que otros plugins le devuelvan lo que guardaran de el con {@link DuelEnterEvent}.
 */
public final class DuelLeaveEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public DuelLeaveEvent(Player player) {
        super(player);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
