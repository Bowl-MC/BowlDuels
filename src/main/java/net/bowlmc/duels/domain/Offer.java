package net.bowlmc.duels.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Lo que apuesta un jugador: huecos de su propio inventario y coins. Los objetos no se mueven hasta que empieza el
 * duelo; aqui solo se apunta de que hueco salen, una copia para comprobar que siguen siendo los mismos y cuantos.
 */
public final class Offer<T> {
    /** Huecos de cada mitad del menu. */
    public static final int MAX_LINES = 20;

    public record Line<T>(int slot, T item, int amount) {
    }

    private final Map<Integer, Line<T>> lines = new LinkedHashMap<>();
    private long coins;

    public List<Line<T>> lines() {
        return new ArrayList<>(lines.values());
    }

    public long coins() {
        return coins;
    }

    public boolean setCoins(long value) {
        boolean changed = coins != value;
        coins = value;
        return changed;
    }

    public boolean isEmpty() {
        return lines.isEmpty() && coins == 0;
    }

    /** Pone el hueco entero en la apuesta o, si ya estaba, lo quita. Devuelve false si no cabe. */
    public boolean toggle(int slot, T item, int amount) {
        if (lines.remove(slot) != null) {
            return true;
        }
        return put(slot, item, amount);
    }

    /** Pone una unidad mas de ese hueco, hasta las que haya. Devuelve si cambio algo. */
    public boolean addOne(int slot, T item, int available) {
        Line<T> line = lines.get(slot);
        if (line == null) {
            return put(slot, item, 1);
        }
        if (line.amount >= available) {
            return false;
        }
        lines.put(slot, new Line<>(slot, line.item, line.amount + 1));
        return true;
    }

    private boolean put(int slot, T item, int amount) {
        if (lines.size() >= MAX_LINES || amount <= 0) {
            return false;
        }
        lines.put(slot, new Line<>(slot, item, amount));
        return true;
    }

    /** Quita la linea que ocupa la posicion {@code index} en el menu. */
    public boolean removeAt(int index) {
        List<Line<T>> all = lines();
        return index >= 0 && index < all.size() && lines.remove(all.get(index).slot) != null;
    }

    /** Quita lo que ya no este en su hueco (gastado, cambiado o retirado por otro plugin). Devuelve si quito algo. */
    public boolean prune(IntFunction<T> inventory, BiPredicate<T, T> same, ToIntFunction<T> amount) {
        return lines.values().removeIf(l -> !held(l, inventory.apply(l.slot), same, amount));
    }

    private static <T> boolean held(Line<T> line, T now, BiPredicate<T, T> same, ToIntFunction<T> amount) {
        return now != null && same.test(line.item, now) && amount.applyAsInt(now) >= line.amount;
    }

    /**
     * Lo que queda en {@code contents} al retirar lo apostado, o null si falta algo de ello. No cambia
     * {@code contents}.
     *
     * @param sized el mismo objeto con otra cantidad
     */
    public static <T> T[] without(T[] contents, List<Line<T>> lines, BiPredicate<T, T> same, ToIntFunction<T> amount,
            BiFunction<T, Integer, T> sized) {
        T[] out = Arrays.copyOf(contents, contents.length);
        for (Line<T> l : lines) {
            T now = out[l.slot];
            if (!held(l, now, same, amount)) {
                return null;
            }
            int left = amount.applyAsInt(now) - l.amount;
            out[l.slot] = left == 0 ? null : sized.apply(now, left);
        }
        return out;
    }
}
