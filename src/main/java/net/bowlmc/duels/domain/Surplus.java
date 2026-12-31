package net.bowlmc.duels.domain;

import java.util.HashMap;
import java.util.Map;

/** Cuentas de objetos por tipo. */
public final class Surplus {
    private Surplus() {
    }

    /**
     * Lo que hay de mas al acabar: solo puede haberlo dado alguien de fuera (una compra, un premio), porque dentro no
     * se fabrica nada. Lo gastado no cuenta.
     */
    public static <K> Map<K, Integer> extra(Map<K, Integer> before, Map<K, Integer> after) {
        Map<K, Integer> out = new HashMap<>();
        after.forEach((k, n) -> {
            int more = n - before.getOrDefault(k, 0);
            if (more > 0) {
                out.put(k, more);
            }
        });
        return out;
    }

    /** Si falta algo de lo que habia. */
    public static <K> boolean missing(Map<K, Integer> before, Map<K, Integer> now) {
        return before.entrySet().stream().anyMatch(e -> now.getOrDefault(e.getKey(), 0) < e.getValue());
    }
}
