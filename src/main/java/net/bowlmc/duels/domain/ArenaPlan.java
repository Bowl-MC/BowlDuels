package net.bowlmc.duels.domain;

/**
 * El plano de una arena: que va en cada bloque, sin decir de que material. Es igual visto desde los dos extremos, para
 * que ninguno salga con ventaja.
 *
 * @param width ancho por dentro
 * @param length largo por dentro
 * @param wall alto de las paredes que se ven
 * @param height alto por dentro, hasta el techo invisible
 */
public record ArenaPlan(int width, int length, int wall, int height) {
    public enum Part { AIR, BASE, FLOOR, WALL, TRIM, LIGHT, COLUMN, PLANT, BARRIER }

    /** Capas por debajo de los pies: base y suelo. */
    public static final int FLOOR_LAYERS = 2;
    /** Bloques entre la pared del fondo y donde sale cada uno. */
    private static final int SPAWN = 3;
    private static final int COLUMN_HEIGHT = 3;
    private static final int LIGHT_EVERY = 6;

    public int sizeX() {
        return width + 2;
    }

    public int sizeY() {
        return height + FLOOR_LAYERS + 1;
    }

    public int sizeZ() {
        return length + 2;
    }

    /** Centro del bloque donde sale cada uno, contando desde la esquina de la arena. */
    public double spawnX() {
        return sizeX() / 2.0;
    }

    public double spawnZ(int side) {
        double near = 1 + SPAWN + 0.5;
        return side == 0 ? near : sizeZ() - near;
    }

    public Part at(int x, int y, int z) {
        boolean edge = x == 0 || z == 0 || x == sizeX() - 1 || z == sizeZ() - 1;
        if (y == 0) {
            return Part.BASE;
        }
        if (y == sizeY() - 1) {
            return Part.BARRIER;
        }
        int up = y - FLOOR_LAYERS;
        if (edge) {
            return edge(x, z, up);
        }
        if (up < 0) {
            return Part.FLOOR;
        }
        if (up < COLUMN_HEIGHT && column(x, z)) {
            return Part.COLUMN;
        }
        return up == 0 && plant(x, z) ? Part.PLANT : Part.AIR;
    }

    private Part edge(int x, int z, int up) {
        if (up >= wall) {
            return Part.BARRIER;
        }
        if (up < 0 || up == wall - 1) {
            return Part.TRIM;
        }
        int along = x == 0 || x == sizeX() - 1 ? Math.min(z, sizeZ() - 1 - z) : Math.min(x, sizeX() - 1 - x);
        return up == wall / 2 && along % LIGHT_EVERY == LIGHT_EVERY / 2 ? Part.LIGHT : Part.WALL;
    }

    /** Cuatro columnas para cubrirse, dos a cada lado del centro. */
    private boolean column(int x, int z) {
        int nearX = Math.min(x, sizeX() - 1 - x);
        int nearZ = Math.min(z, sizeZ() - 1 - z);
        return nearX == sizeX() / 4 && nearZ == sizeZ() / 3;
    }

    private boolean plant(int x, int z) {
        return Math.min(z, sizeZ() - 1 - z) > SPAWN + 3 && noise(x, z, 7) % 30 == 0;
    }

    /** Numero fijo de cada casilla, para variar el suelo. La casilla de enfrente tiene el mismo. */
    public int noise(int x, int z, int salt) {
        int ox = sizeX() - 1 - x;
        int oz = sizeZ() - 1 - z;
        boolean first = z < oz || z == oz && x <= ox;
        int h = (first ? x : ox) * 374761393 + (first ? z : oz) * 668265263 + salt * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return (h ^ h >>> 16) & 0x7fffffff;
    }
}
