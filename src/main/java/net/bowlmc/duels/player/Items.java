package net.bowlmc.duels.player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;

/** Cuentas y movimientos con los 41 huecos de un jugador, sin tocarlo a el. */
public final class Items {
    /** Barra e inventario. Despues van la armadura y la segunda mano. */
    public static final int STORAGE = 36;

    /** Un inventario ya repartido y lo que no cupo. */
    public record Packed(ItemStack[] contents, List<ItemStack> rest) {
    }

    private Items() {
    }

    public static List<ItemStack> present(ItemStack... items) {
        return Arrays.stream(items).filter(Objects::nonNull).filter(i -> !i.isEmpty()).toList();
    }

    public static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = items[i] == null || items[i].isEmpty() ? null : items[i].clone();
        }
        return out;
    }

    /** Cuantos hay de cada tipo, tambien dentro de cajas y sacos. */
    public static Map<Material, Integer> count(Collection<ItemStack> items) {
        Map<Material, Integer> out = new HashMap<>();
        count(items, 1, out);
        return out;
    }

    private static void count(Collection<ItemStack> items, int times, Map<Material, Integer> out) {
        for (ItemStack i : items) {
            if (i == null || i.isEmpty()) {
                continue;
            }
            out.merge(i.getType(), i.getAmount() * times, Integer::sum);
            if (i.hasItemMeta()) {
                if (i.getItemMeta() instanceof BundleMeta b && b.hasItems()) {
                    count(b.getItems(), i.getAmount() * times, out);
                } else if (i.getItemMeta() instanceof BlockStateMeta m && m.hasBlockState()
                        && m.getBlockState() instanceof Container c) {
                    count(present(c.getSnapshotInventory().getContents()), i.getAmount() * times, out);
                }
            }
        }
    }

    /** Tipo, cantidad y nombre, para los registros. */
    public static String describe(ItemStack item, int amount) {
        Component name = item.hasItemMeta() ? item.getItemMeta().displayName() : null;
        return amount + "x " + item.getType().getKey().getKey()
                + (name == null ? "" : " \"" + PlainTextComponentSerializer.plainText().serialize(name) + "\"");
    }

    /** Mete en los huecos lo que quepa, sin tocar la armadura ni la segunda mano. */
    public static Packed add(ItemStack[] contents, Collection<ItemStack> more) {
        ItemStack[] out = copy(contents);
        Inventory inv = Bukkit.createInventory(null, STORAGE);
        inv.setStorageContents(Arrays.copyOf(out, STORAGE));
        List<ItemStack> rest = new ArrayList<>(
                inv.addItem(more.stream().map(ItemStack::clone).toArray(ItemStack[]::new)).values());
        System.arraycopy(copy(inv.getStorageContents()), 0, out, 0, STORAGE);
        return new Packed(out, rest);
    }

    /**
     * Separa de {@code contents} lo que sobra segun {@code extra}. Empieza por lo que no se parece a nada de lo que
     * habia ({@code before}). Quita lo separado de {@code contents}.
     */
    public static List<ItemStack> pull(ItemStack[] contents, Map<Material, Integer> extra,
            Collection<ItemStack> before) {
        Map<Material, Integer> left = new HashMap<>(extra);
        List<ItemStack> out = new ArrayList<>();
        for (boolean onlyNew : new boolean[] {true, false}) {
            for (int i = 0; i < contents.length; i++) {
                ItemStack item = contents[i];
                int want = item == null ? 0 : left.getOrDefault(item.getType(), 0);
                if (want <= 0 || onlyNew && before.stream().anyMatch(item::isSimilar)) {
                    continue;
                }
                int n = Math.min(want, item.getAmount());
                out.add(item.asQuantity(n));
                contents[i] = n == item.getAmount() ? null : item.asQuantity(item.getAmount() - n);
                left.merge(item.getType(), -n, Integer::sum);
            }
        }
        return out;
    }
}
