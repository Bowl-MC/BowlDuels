package net.bowlmc.duels.gui;

import com.google.common.collect.ImmutableMultimap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.bowlmc.kit.menu.ItemBuilder;
import net.bowlmc.kit.menu.Menu;
import net.bowlmc.kit.menu.Wave;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** El estilo de los menus de duelos: cristales calidos con una onda que sale del centro, como en /token. */
abstract class WarmMenu extends Menu {
    /** De oscuro a claro y vuelta, para que la onda no de saltos. */
    private static final List<Material> WARM = List.of(Material.BROWN_STAINED_GLASS_PANE,
            Material.ORANGE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE,
            Material.ORANGE_STAINED_GLASS_PANE);
    /** Cada paso dura dos: mas suave y la mitad de cambios que mandar. */
    private static final int SLOW = 2;

    protected final Screens screens;
    private final Wave wave;

    WarmMenu(Screens screens, Player p, Component title, int rows, int center) {
        super(screens.messages, p, title, rows);
        this.screens = screens;
        this.wave = new Wave(center, WARM);
    }

    @Override
    public final boolean animated() {
        return true;
    }

    @Override
    protected Material backgroundAt(int slot, int frame) {
        return wave.at(slot, frame / SLOW);
    }

    protected final ItemBuilder head(OfflinePlayer who) {
        return item(Material.PLAYER_HEAD).head(who);
    }

    /** Las dos cabezas enfrentadas, con las espadas en medio. */
    protected final void versus(int middle, String rival, OfflinePlayer other) {
        set(middle - 1, head(viewer).name("menu.you", Map.of("player", viewer.getName())).build());
        set(middle, dress(new ItemStack(Material.NETHERITE_SWORD), item(Material.STONE).name("menu.versus")));
        set(middle + 1, head(other).name("menu.rival", Map.of("player", rival)).build());
    }

    /** El objeto tal cual se guardo, con otro nombre y otra descripcion. */
    protected static ItemStack dress(ItemStack icon, ItemBuilder text) {
        ItemMeta from = text.build().getItemMeta();
        ItemStack out = icon.clone();
        out.editMeta(m -> {
            m.displayName(from.displayName());
            m.lore(from.lore());
            // Sin esto, un arma ensena su dano aunque se pida ocultarlo.
            m.setAttributeModifiers(ImmutableMultimap.of());
            m.addItemFlags(ItemFlag.values());
            if (from.hasEnchantmentGlintOverride()) {
                m.setEnchantmentGlintOverride(from.getEnchantmentGlintOverride());
            }
        });
        return out;
    }

    protected final void back(int slot, Runnable action) {
        button(slot, backButton(), t -> {
            Screens.click(viewer);
            action.run();
        });
    }

    /** Flechas de pagina, solo si hay a donde ir. */
    protected final void pages(int page, int pages, int before, int after, Consumer<Integer> go) {
        Map<String, String> args = Map.of("page", String.valueOf(page + 1), "pages", String.valueOf(pages));
        if (page > 0) {
            button(before, item(Material.ARROW).name("menu.page-before").lore("menu.page-lore", args).build(), t -> {
                Screens.click(viewer);
                go.accept(page - 1);
            });
        }
        if (page < pages - 1) {
            button(after, item(Material.ARROW).name("menu.page-after").lore("menu.page-lore", args).build(), t -> {
                Screens.click(viewer);
                go.accept(page + 1);
            });
        }
    }
}
