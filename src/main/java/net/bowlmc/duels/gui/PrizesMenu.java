package net.bowlmc.duels.gui;

import java.util.List;
import java.util.Map;
import net.bowlmc.duels.player.Prizes;
import net.bowlmc.kit.menu.Menu;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Lo que tiene por recoger. Cada clic se lleva un objeto. */
final class PrizesMenu extends Menu {
    private static final int SHOWN = 45;

    private final Screens screens;

    PrizesMenu(Screens screens, Player p) {
        super(screens.messages, p, screens.messages.plain("menu.title.prizes", Map.of()), 6);
        this.screens = screens;
    }

    @Override
    protected void render() {
        List<Prizes.Pending> mine = screens.prizes.of(viewer.getUniqueId());
        for (int i = 0; i < Math.min(SHOWN, mine.size()); i++) {
            Prizes.Pending x = mine.get(i);
            button(i, x.item().clone(), t -> {
                take(x);
                refresh();
            });
        }
        button(49, item(Material.HOPPER).name("menu.take-all", Map.of("count", String.valueOf(mine.size())))
                .lore("menu.take-all-lore").build(), t -> {
            for (Prizes.Pending x : mine) {
                if (!take(x)) {
                    break;
                }
            }
            refresh();
        });
    }

    private boolean take(Prizes.Pending x) {
        // Puede haber empezado un duelo con el menu abierto.
        if (screens.duels.duelOpen(viewer.getUniqueId())) {
            viewer.closeInventory();
            return false;
        }
        if (!screens.prizes.take(viewer, x.id())) {
            messages.send(viewer, "prizes.full", Map.of());
            return false;
        }
        viewer.playSound(viewer.getLocation(), "entity.item.pickup", 0.6f, 1.2f);
        return true;
    }
}
