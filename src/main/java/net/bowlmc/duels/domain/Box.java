package net.bowlmc.duels.domain;

/** Una caja de bloques, con los dos extremos dentro. */
public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static Box of(int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
        return new Box(x, y, z, x + sizeX - 1, y + sizeY - 1, z + sizeZ - 1);
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public int volume() {
        return sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(double x, double y, double z) {
        return x >= minX && x < maxX + 1 && y >= minY && y < maxY + 1 && z >= minZ && z < maxZ + 1;
    }

    /** Cae por debajo, sin salirse por los lados. */
    public boolean below(double y) {
        return y < minY;
    }

    /** Orden de los bloques: primero x, luego z, luego y. */
    public int index(int dx, int dy, int dz) {
        return dx + sizeX() * (dz + sizeZ() * dy);
    }

    public int dx(int index) {
        return index % sizeX();
    }

    public int dz(int index) {
        return index / sizeX() % sizeZ();
    }

    public int dy(int index) {
        return index / (sizeX() * sizeZ());
    }
}
