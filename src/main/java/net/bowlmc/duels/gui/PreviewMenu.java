package net.bowlmc.duels.gui;

import java.util.Map;
import net.bowlmc.duels.loadout.Kit;
import net.bowlmc.kit.menu.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Ver un kit, o lo que lleva el rival, sin poder tocarlo. */
final class PreviewMenu extends WarmMenu {
    private static final int BACK = 53;

    private final ItemStack[] items;
    private final Menu back;

    static PreviewMenu kit(Screens screens, Player p, Kit kit, Menu back) {
        return new PreviewMenu(screens, p, screens.messages.plain("menu.title.look-kit", Map.of("kit", kit.id())),
                kit.items(), back);
    }

    static PreviewMenu player(Screens screens, Player p, String name, ItemStack[] items, Menu back) {
        return new PreviewMenu(screens, p, screens.messages.plain("menu.title.preview", Map.of("name", name)), items,
                back);
    }

    private PreviewMenu(Screens screens, Player p, Component title, ItemStack[] items, Menu back) {
        super(screens, p, title, 6, 49);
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
        back(BACK, back::open);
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
