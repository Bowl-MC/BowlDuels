package net.bowlmc.duels.domain;

import java.util.ArrayList;
import java.util.List;

/** Reparto de botones en las siete columnas de dentro de un cofre. */
public final class Slots {
    public static final int COLUMNS = 7;

    private Slots() {
    }

    /**
     * Huecos para {@code count} botones centrados en {@code rows} filas a partir de la fila {@code first}. Con un
     * numero par en una fila, el del medio se queda libre para que siga centrado.
     */
    public static List<Integer> centered(int count, int first, int rows) {
        int n = Math.min(count, rows * COLUMNS);
        List<Integer> out = new ArrayList<>();
        if (n <= 0) {
            return out;
        }
        int used = (n + COLUMNS - 1) / COLUMNS;
        int top = first + (rows - used) / 2;
        for (int row = 0; row < used; row++) {
            int here = n / used + (row < n % used ? 1 : 0);
            int half = here / 2;
            for (int i = 0; i < here; i++) {
                int shift = here % 2 == 1 || i < half ? i - half : i - half + 1;
                out.add((top + row) * 9 + 4 + shift);
            }
        }
        return out;
    }

    /** Cuantas paginas hacen falta. Al menos una. */
    public static int pages(int count, int size) {
        return Math.max(1, (count + size - 1) / size);
    }

    /** Lo que toca en esa pagina. Si ya no existe, la ultima. */
    public static <T> List<T> page(List<T> all, int page, int size) {
        int p = Math.clamp(page, 0, pages(all.size(), size) - 1);
        return all.subList(p * size, Math.min(all.size(), (p + 1) * size));
    }
}
