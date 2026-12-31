package net.bowlmc.duels.duel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.bowlmc.duels.domain.Surplus;
import net.bowlmc.duels.player.Items;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Con que se queda cada uno al acabar un duelo con inventario propio. Todo lo que habia acaba en un sitio y solo en
 * uno.
 *
 * @param contents inventario final de cada uno
 * @param prizes lo que no le cabe a cada uno
 */
record Spoils(ItemStack[][] contents, List<List<ItemStack>> prizes) {

    /** Un objeto que estaba en el suelo o clavado, y de quien era. */
    record Loose(ItemStack item, int owner) {
    }

    /**
     * @param before lo que llevaba cada uno al empezar
     * @param now lo que lleva cada uno
     * @param winner -1 si no gana nadie: cada uno sigue con lo suyo
     */
    static Spoils split(ItemStack[][] before, ItemStack[][] now, List<Loose> ground, int winner) {
        ItemStack[][] contents = {Items.copy(now[0]), Items.copy(now[1])};
        List<List<ItemStack>> gains = List.of(new ArrayList<>(), new ArrayList<>());
        for (Loose l : ground) {
            gains.get(winner < 0 ? l.owner() : winner).add(l.item());
        }
        if (winner >= 0) {
            int loser = 1 - winner;
            List<ItemStack> kept = Items.pull(contents[loser], fromOutside(before, now, ground, loser),
                    Items.present(before[loser]));
            gains.get(winner).addAll(Items.present(contents[loser]));
            contents[loser] = Items.add(new ItemStack[contents[loser].length], kept).contents();
        }
        List<List<ItemStack>> prizes = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Items.Packed p = Items.add(contents[i], gains.get(i));
            contents[i] = p.contents();
            prizes.add(p.rest());
        }
        return new Spoils(contents, prizes);
    }

    /** Lo que le dio alguien de fuera a mitad (una compra, un premio): eso no se apostaba. */
    private static Map<Material, Integer> fromOutside(ItemStack[][] before, ItemStack[][] now, List<Loose> ground,
            int side) {
        Collection<ItemStack> allBefore = join(before);
        List<ItemStack> allNow = join(now);
        ground.forEach(l -> allNow.add(l.item()));
        Map<Material, Integer> total = Surplus.extra(Items.count(allBefore), Items.count(allNow));
        Map<Material, Integer> own = Surplus.extra(Items.count(Items.present(before[side])),
                Items.count(Items.present(now[side])));
        Map<Material, Integer> out = new HashMap<>();
        own.forEach((type, n) -> out.put(type, Math.min(n, total.getOrDefault(type, 0))));
        return out;
    }

    private static List<ItemStack> join(ItemStack[][] both) {
        List<ItemStack> out = new ArrayList<>(Items.present(both[0]));
        out.addAll(Items.present(both[1]));
        return out;
    }
}
