package net.bowlmc.duels.arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.bowlmc.duels.domain.Box;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.structure.Structure;

/** Como tiene que quedar una arena, bloque a bloque. Ocupa dos bytes por bloque. */
public final class ArenaTemplate {
    private final Box box;
    private final List<BlockData> palette = new ArrayList<>();
    private final short[] cells;
    /** Carteles, estandartes, cabezas: ademas del bloque llevan datos. */
    private final Map<Integer, BlockState> tiles = new HashMap<>();

    private ArenaTemplate(Box box) {
        this.box = box;
        this.cells = new short[box.volume()];
        palette.add(Material.AIR.createBlockData());
    }

    /** Null si la estructura no es del tamano de la arena. */
    public static ArenaTemplate of(Structure s, Box box) {
        var size = s.getSize();
        if (size.getBlockX() != box.sizeX() || size.getBlockY() != box.sizeY() || size.getBlockZ() != box.sizeZ()
                || s.getPalettes().isEmpty()) {
            return null;
        }
        ArenaTemplate t = new ArenaTemplate(box);
        Map<BlockData, Short> known = new HashMap<>();
        for (BlockState b : s.getPalettes().getFirst().getBlocks()) {
            int i = box.index(b.getX(), b.getY(), b.getZ());
            BlockData d = b.getBlockData();
            t.cells[i] = known.computeIfAbsent(d, x -> {
                t.palette.add(x);
                return (short) (t.palette.size() - 1);
            });
            if (b instanceof TileState) {
                t.tiles.put(i, b);
            }
        }
        return t;
    }

    public int size() {
        return cells.length;
    }

    /** Deja bien ese bloque. Devuelve si habia que cambiarlo. */
    public boolean fix(World w, int i) {
        int x = box.minX() + box.dx(i);
        int y = box.minY() + box.dy(i);
        int z = box.minZ() + box.dz(i);
        BlockData want = palette.get(cells[i]);
        if (w.getBlockData(x, y, z).equals(want)) {
            return false;
        }
        w.getBlockAt(x, y, z).setBlockData(want, false);
        BlockState tile = tiles.get(i);
        if (tile != null) {
            tile.copy(new Location(w, x, y, z)).update(true, false);
        }
        return true;
    }
}
