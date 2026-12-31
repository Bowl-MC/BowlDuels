package net.bowlmc.duels.loadout;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.bowlmc.duels.player.Items;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Lo que trae un kit, en pocas palabras. */
public final class Summary {
    private Summary() {
    }

    /** Cuantas armas, piezas de armadura, totems y manzanas. En ese orden y solo lo que hay. */
    public static Map<String, Integer> of(ItemStack[] items) {
        Map<String, Integer> out = new LinkedHashMap<>();
        List.of("weapons", "armor", "totems", "apples").forEach(k -> out.put(k, 0));
        for (ItemStack i : Items.present(items)) {
            String kind = kind(i.getType());
            if (kind != null) {
                out.merge(kind, i.getAmount(), Integer::sum);
            }
        }
        out.values().removeIf(n -> n == 0);
        return out;
    }

    private static String kind(Material m) {
        if (Icons.weapon(m)) {
            return "weapons";
        }
        if (m == Material.TOTEM_OF_UNDYING) {
            return "totems";
        }
        if (m == Material.GOLDEN_APPLE || m == Material.ENCHANTED_GOLDEN_APPLE) {
            return "apples";
        }
        EquipmentSlot slot = m.isItem() ? m.getEquipmentSlot() : EquipmentSlot.HAND;
        return slot.isArmor() && m.getMaxStackSize() == 1 ? "armor" : null;
    }
}
