package net.bowlmc.duels.domain;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Retos pendientes, por quien lo manda y quien lo recibe. Cada uno lleva sus condiciones. */
public final class Requests<T> {
    private record Key(UUID from, UUID to) {
    }

    private record Pending<T>(T value, long until) {
    }

    private final Map<Key, Pending<T>> pending = new HashMap<>();

    /** Un reto nuevo sustituye al anterior de los mismos dos. */
    public void put(UUID from, UUID to, T value, long until) {
        pending.put(new Key(from, to), new Pending<>(value, until));
    }

    public Optional<T> get(UUID from, UUID to, long now) {
        Pending<T> p = pending.get(new Key(from, to));
        return p == null || p.until <= now ? Optional.empty() : Optional.of(p.value);
    }

    /** Quienes le han retado, por orden de llegada. */
    public List<UUID> to(UUID player, long now) {
        return pending.entrySet().stream().filter(x -> x.getKey().to.equals(player) && x.getValue().until > now)
                .sorted(Comparator.comparingLong(x -> x.getValue().until)).map(x -> x.getKey().from).toList();
    }

    /** Gasta el reto. */
    public Optional<T> take(UUID from, UUID to, long now) {
        Optional<T> p = get(from, to, now);
        pending.remove(new Key(from, to));
        return p;
    }

    public void forget(UUID player) {
        pending.keySet().removeIf(k -> k.from.equals(player) || k.to.equals(player));
    }

    public void purge(long now) {
        pending.values().removeIf(p -> p.until <= now);
    }
}
