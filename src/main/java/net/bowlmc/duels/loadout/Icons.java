package net.bowlmc.duels.loadout;

import java.util.List;
import java.util.Set;
import net.bowlmc.duels.player.Items;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

/** El objeto que representa a un kit en los menus y que es cada cosa de las que trae. */
public final class Icons {
    private static final Set<Material> RANGED = Set.of(Material.BOW, Material.CROSSBOW, Material.TRIDENT,
            Material.MACE);

    private Icons() {
    }

    /** El mismo aspecto (textura, modelo, cara) sin nada de lo demas: nombre, descripcion, encantamientos o datos. */
    public static ItemStack clean(ItemStack item) {
        ItemStack out = item.asOne();
        out.editMeta(m -> {
            m.displayName(null);
            m.lore(null);
            m.removeEnchantments();
            m.setAttributeModifiers(null);
            m.getPersistentDataContainer().getKeys().forEach(m.getPersistentDataContainer()::remove);
            if (m instanceof EnchantmentStorageMeta book) {
                List.copyOf(book.getStoredEnchants().keySet()).forEach(book::removeStoredEnchant);
            }
            if (m instanceof Damageable d && d.hasDamage()) {
                d.setDamage(0);
            }
            if (m instanceof BundleMeta b) {
                b.setItems(null);
            }
            if (m instanceof BlockStateMeta b && b.hasBlockState() && b.getBlockState() instanceof Container) {
                b.clearBlockState();
            }
        });
        return out;
    }

    /** Lo que lleva en la mano o, si no lleva nada, la primera arma del kit. */
    public static ItemStack choose(ItemStack hand, ItemStack[] items) {
        if (hand != null && !hand.isEmpty()) {
            return clean(hand);
        }
        List<ItemStack> all = Items.present(items);
        return clean(all.stream().filter(i -> weapon(i.getType())).findFirst().orElse(all.getFirst()));
    }

    public static boolean weapon(Material m) {
        return m.name().endsWith("_SWORD") || m.name().endsWith("_AXE") || RANGED.contains(m);
    }
}
