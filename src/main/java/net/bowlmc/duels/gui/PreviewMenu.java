package net.bowlmc.duels.gui;

import java.util.Map;
import net.bowlmc.kit.menu.Menu;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Ver un kit, o lo que lleva el rival, sin poder tocarlo. */
final class PreviewMenu extends Menu {
    private static final int BACK = 53;

    private final ItemStack[] items;
    private final Menu back;

    PreviewMenu(Screens screens, Player p, String name, ItemStack[] items, Menu back) {
        super(screens.messages, p, screens.messages.plain("menu.title.preview", Map.of("name", name)), 6);
        this.items = items;
        this.back = back;
    }

    @Override
    protected void render() {
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null) {
                set(slot(i), items[i].clone());
            }
        }
        button(BACK, backButton(), t -> back.open());
    }

    /** Inventario arriba, barra en la cuarta fila y armadura y segunda mano en la ultima. */
    private static int slot(int i) {
        if (i < 9) {
            return 27 + i;
        }
        if (i < 36) {
            return i - 9;
        }
        return i < 40 ? 45 + (39 - i) : 50;
    }
}
