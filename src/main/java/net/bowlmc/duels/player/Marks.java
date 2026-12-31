package net.bowlmc.duels.player;

import java.util.Arrays;
import java.util.List;
import java.util.stream.LongStream;
import net.bowlmc.duels.domain.Snapshot;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Datos ocultos del jugador. Van en el mismo archivo que su inventario, asi que siempre dicen la verdad sobre el:
 * aunque el servidor se caiga, los dos son del mismo momento.
 */
public final class Marks {
    private final NamespacedKey duel;
    private final NamespacedKey returned;
    private final NamespacedKey place;
    private final NamespacedKey taken;

    public Marks(Plugin plugin) {
        duel = new NamespacedKey(plugin, "duel");
        returned = new NamespacedKey(plugin, "returned");
        place = new NamespacedKey(plugin, "place");
        taken = new NamespacedKey(plugin, "taken");
    }

    private static PersistentDataContainer data(Player p) {
        return p.getPersistentDataContainer();
    }

    /** Lo que lleva encima es de un duelo sin cerrar. */
    public void entered(Player p, long id) {
        data(p).set(duel, PersistentDataType.LONG, id);
    }

    public boolean hasOpenDuel(Player p) {
        return data(p).has(duel);
    }

    /** Ya tiene lo suyo de ese duelo y de los anteriores. */
    public void returned(Player p, long id) {
        data(p).remove(duel);
        data(p).set(returned, PersistentDataType.LONG, id);
    }

    public long lastReturned(Player p) {
        return data(p).getOrDefault(returned, PersistentDataType.LONG, 0L);
    }

    public void forgetDuel(Player p) {
        data(p).remove(duel);
    }

    /** Sitio al que falta llevarlo. */
    public void place(Player p, Snapshot.Place at) {
        data(p).set(place, PersistentDataType.STRING, String.join(";", String.valueOf(at.x()),
                String.valueOf(at.y()), String.valueOf(at.z()), String.valueOf(at.yaw()),
                String.valueOf(at.pitch()), at.world()));
    }

    /** Null si no hay ninguno pendiente. */
    public Snapshot.Place place(Player p) {
        String text = data(p).get(place, PersistentDataType.STRING);
        if (text == null) {
            return null;
        }
        String[] t = text.split(";", 6);
        return new Snapshot.Place(t[5], Double.parseDouble(t[0]), Double.parseDouble(t[1]), Double.parseDouble(t[2]),
                Float.parseFloat(t[3]), Float.parseFloat(t[4]));
    }

    public void arrived(Player p) {
        data(p).remove(place);
    }

    /** Premios ya recogidos que aun no se han borrado de la base de datos. */
    public List<Long> taken(Player p) {
        long[] ids = data(p).get(taken, PersistentDataType.LONG_ARRAY);
        return ids == null ? List.of() : Arrays.stream(ids).boxed().toList();
    }

    public void take(Player p, long id) {
        data(p).set(taken, PersistentDataType.LONG_ARRAY,
                LongStream.concat(taken(p).stream().mapToLong(Long::longValue), LongStream.of(id)).toArray());
    }

    public void clearTaken(Player p) {
        data(p).remove(taken);
    }
}
