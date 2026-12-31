package net.bowlmc.duels.listener;

import net.bowlmc.duels.bet.BetMenu;
import net.bowlmc.duels.bet.Bets;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.hook.Combat;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryView;

/** En la ventana de la apuesta no se mueve ni un objeto: todos los clics se cancelan y se interpretan. */
public final class BetListener implements Listener {
    private final Bets bets;
    private final DuelManager duels;
    private final Combat combat;

    public BetListener(Bets bets, DuelManager duels, Combat combat) {
        this.bets = bets;
        this.duels = duels;
        this.combat = combat;
    }

    private static BetMenu.Holder holder(InventoryView view) {
        return view.getTopInventory().getHolder(false) instanceof BetMenu.Holder h ? h : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        BetMenu.Holder h = holder(e.getView());
        if (h == null) {
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() != null && e.getWhoClicked() instanceof Player p) {
            boolean own = e.getClickedInventory().equals(p.getInventory());
            bets.click(p, h.table(), h.side(), own, e.getSlot(), e.getClick());
        }
    }

    /** Por si otro plugin quita la cancelacion por el camino. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void keepCancelled(InventoryClickEvent e) {
        if (holder(e.getView()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (holder(e.getView()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof BetMenu.Holder h && e.getPlayer() instanceof Player p) {
            bets.closed(p, h.table());
        }
    }

    /**
     * Antes que MONITOR, que es donde se apunta el combate de los demas: PvPManager cierra la ventana al marcarlo y
     * para entonces ya hay que saber que es por eso.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (e.getEntity() instanceof Player victim && e.getDamageSource().getCausingEntity() instanceof Player by
                && !by.equals(victim)) {
            for (Player p : new Player[] {victim, by}) {
                if (duels.betting(p.getUniqueId())) {
                    combat.hit(p, DuelManager.now());
                }
            }
        }
    }
}
