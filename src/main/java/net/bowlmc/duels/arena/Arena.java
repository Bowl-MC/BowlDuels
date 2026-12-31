package net.bowlmc.duels.arena;

import java.util.HashSet;
import java.util.Set;
import net.bowlmc.duels.domain.Box;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Una arena y como esta ahora. */
public final class Arena {
    public enum State { FREE, BUSY, CLEANING, CLOSED }

    /** Donde sale cada uno. */
    public record Spawn(double x, double y, double z, float yaw) {
        public Location in(World w) {
            return new Location(w, x, y, z, yaw, 0);
        }
    }

    final String name;
    final String theme;
    final int slot;
    final Box box;
    final Spawn[] spawns;
    /** La abrio un admin para retocarla: no se juega ni se limpia hasta guardarla. */
    boolean editing;
    ArenaTemplate template;
    State state = State.CLOSED;
    /** Bloques puestos en el duelo: los unicos que se pueden romper. */
    private final Set<Long> placed = new HashSet<>();

    Arena(String name, String theme, int slot, Box box, Spawn[] spawns, boolean editing) {
        this.name = name;
        this.theme = theme;
        this.slot = slot;
        this.box = box;
        this.spawns = spawns;
        this.editing = editing;
    }

    public String name() {
        return name;
    }

    public String theme() {
        return theme;
    }

    public Box box() {
        return box;
    }

    public State state() {
        return state;
    }

    public boolean editing() {
        return editing;
    }

    public boolean hasTemplate() {
        return template != null;
    }

    public Location spawn(World w, int side) {
        return spawns[side].in(w);
    }

    public boolean contains(Location l) {
        return box.contains(l.getX(), l.getY(), l.getZ());
    }

    public boolean contains(Block b) {
        return box.contains(b.getX(), b.getY(), b.getZ());
    }

    public void placed(Block b) {
        placed.add(b.getBlockKey());
    }

    public boolean isPlaced(Block b) {
        return placed.contains(b.getBlockKey());
    }

    void forgetPlaced() {
        placed.clear();
    }
}
