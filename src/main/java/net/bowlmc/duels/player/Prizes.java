package net.bowlmc.duels.player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.bowlmc.duels.domain.Ids;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.DuelStore;
import net.bowlmc.duels.storage.Prize;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Lo que un jugador tiene por recoger. Al recogerlo se apunta en el propio jugador, junto a su inventario, y se borra
 * de la base cuando su archivo ya esta guardado: ni se pierde ni sale dos veces.
 */
public final class Prizes {
    public record Pending(long id, ItemStack item) {
    }

    private static final long SAVED_TICKS = 40L;

    private final Plugin plugin;
    private final DataThread data;
    private final DuelStore store;
    private final Marks marks;
    private final Ids ids;
    private final Logger logger;
    private final Map<UUID, List<Pending>> loaded = new HashMap<>();

    public Prizes(Plugin plugin, DataThread data, DuelStore store, Marks marks, Ids ids) {
        this.plugin = plugin;
        this.data = data;
        this.store = store;
        this.marks = marks;
        this.ids = ids;
        this.logger = plugin.getLogger();
    }

    /** Premios listos para guardar junto al resultado de un duelo, o con duelo 0 si no son de ninguno. */
    public List<Prize> prepare(long duel, UUID player, Collection<ItemStack> items) {
        return items.stream().map(i -> new Prize(ids.next(), duel, player, i.serializeAsBytes())).toList();
    }

    /** Ya estan guardados: se ensenan si el jugador esta dentro. */
    public void show(Collection<Prize> saved) {
        for (Prize p : saved) {
            List<Pending> mine = loaded.get(p.player());
            if (mine != null) {
                mine.add(new Pending(p.id(), ItemStack.deserializeBytes(p.item())));
            }
        }
    }

    /** Guarda algo que no es de un duelo (lo que le ha dado otro plugin a mitad). */
    public void keep(UUID player, Collection<ItemStack> items) {
        if (items.isEmpty()) {
            return;
        }
        List<Prize> prizes = prepare(0, player, items);
        data.run(() -> {
            store.addPrizes(prizes);
            return null;
        }, done -> show(prizes), () -> logger.severe("Sin guardar para " + player + ": " + items));
    }

    /** Lee los suyos y luego llama a {@code then} con cuantos tiene. */
    public void load(Player p, java.util.function.IntConsumer then) {
        UUID id = p.getUniqueId();
        data.run(() -> store.prizes(id), rows -> {
            if (!p.isOnline() || loaded.containsKey(id)) {
                return;
            }
            Set<Long> taken = new HashSet<>(marks.taken(p));
            List<Pending> mine = new ArrayList<>();
            for (Prize row : rows) {
                if (!taken.contains(row.id())) {
                    mine.add(new Pending(row.id(), ItemStack.deserializeBytes(row.item())));
                }
            }
            loaded.put(id, mine);
            if (!taken.isEmpty()) {
                // Lo dice su archivo, asi que ya los tiene.
                data.run(() -> {
                    store.removePrizes(taken);
                    return null;
                }, done -> {
                    // Solo si entre medias no ha recogido otro.
                    if (p.isOnline() && taken.containsAll(marks.taken(p))) {
                        marks.clearTaken(p);
                    }
                }, () -> { });
            }
            then.accept(mine.size());
        }, () -> { });
    }

    public List<Pending> of(UUID player) {
        return List.copyOf(loaded.getOrDefault(player, List.of()));
    }

    /** Devuelve false si no le cabe. */
    public boolean take(Player p, long prize) {
        List<Pending> mine = loaded.getOrDefault(p.getUniqueId(), List.of());
        Pending found = mine.stream().filter(x -> x.id() == prize).findFirst().orElse(null);
        if (found == null) {
            return true;
        }
        if (p.getInventory().firstEmpty() < 0) {
            return false;
        }
        mine.remove(found);
        marks.take(p, prize);
        if (found.item().getAmount() <= found.item().getMaxStackSize()) {
            p.getInventory().addItem(found.item());
        } else {
            // Un monton mas grande de lo normal: addItem lo partiria y lo que no cupiera se perderia.
            p.getInventory().setItem(p.getInventory().firstEmpty(), found.item());
        }
        return true;
    }

    /** Su archivo se guarda justo despues de salir: entonces ya se pueden borrar los que recogio. */
    public void quit(Player p) {
        loaded.remove(p.getUniqueId());
        List<Long> taken = marks.taken(p);
        if (!taken.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> data.run(() -> store.removePrizes(taken)), SAVED_TICKS);
        }
    }
}
