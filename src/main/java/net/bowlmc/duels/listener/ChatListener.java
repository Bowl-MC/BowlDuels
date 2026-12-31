package net.bowlmc.duels.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.bowlmc.duels.gui.Screens;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** La apuesta escrita en el chat. El evento antiguo sale antes y lo leen otros plugins: hay que cortar en los dos. */
public final class ChatListener implements Listener {
    private final Screens screens;

    public ChatListener(Screens screens) {
        this.screens = screens;
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOWEST)
    public void onOldChat(AsyncPlayerChatEvent e) {
        if (screens.typed(e.getPlayer(), e.getMessage())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        if (screens.typed(e.getPlayer(), PlainTextComponentSerializer.plainText().serialize(e.originalMessage()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        screens.forget(e.getPlayer().getUniqueId());
    }
}
