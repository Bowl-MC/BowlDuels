package net.bowlmc.duels.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * El jugador acaba de aparecer en la arena, ya con lo que va a usar y con la vida llena. Para que otros plugins dejen a
 * cero lo que guarden de el: esperas de habilidades, cargas...
 */
public final class DuelEnterEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public DuelEnterEvent(Player player) {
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
