package net.bowlmc.duels.gui;

import java.util.List;
import java.util.Map;
import net.bowlmc.duels.domain.Slots;
import net.bowlmc.duels.player.Prizes;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Lo que tiene por recoger. Cada clic se lleva un objeto. */
final class PrizesMenu extends WarmMenu {
    private static final int FIRST = 1;
    private static final int ROWS = 4;
    private static final int PER_PAGE = ROWS * Slots.COLUMNS;
    private static final int TITLE = 4;
    private static final int EMPTY = 22;
    private static final int BACK = 45;
    private static final int BEFORE = 47;
    private static final int ALL = 49;
    private static final int AFTER = 51;

    private int page;

    PrizesMenu(Screens screens, Player p) {
        super(screens, p, screens.messages.plain("menu.title.prizes", Map.of()), 6, EMPTY);
    }

    @Override
    protected void render() {
        List<Prizes.Pending> mine = screens.prizes.of(viewer.getUniqueId());
        Map<String, String> args = Map.of("count", String.valueOf(mine.size()));
        back(BACK, () -> screens.main(viewer));
        if (mine.isEmpty()) {
            set(EMPTY, item(Material.CHEST_MINECART).name("menu.prizes-none").lore("menu.prizes-none-lore").build());
            return;
        }
        set(TITLE, item(Material.CHEST).name("menu.prizes", args).lore("menu.prizes-take-lore").build());
        int pages = Slots.pages(mine.size(), PER_PAGE);
        page = Math.min(page, pages - 1);
        List<Prizes.Pending> shown = Slots.page(mine, page, PER_PAGE);
        List<Integer> slots = Slots.centered(shown.size(), FIRST, ROWS);
        for (int i = 0; i < shown.size(); i++) {
            Prizes.Pending x = shown.get(i);
            button(slots.get(i), x.item().clone(), t -> {
                take(x);
                refresh();
            });
        }
        pages(page, pages, BEFORE, AFTER, p -> {
            page = p;
            refresh();
        });
        button(ALL, item(Material.HOPPER).name("menu.take-all", args).lore("menu.take-all-lore").build(), t -> {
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
