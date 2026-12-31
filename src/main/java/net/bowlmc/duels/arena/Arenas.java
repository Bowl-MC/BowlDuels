package net.bowlmc.duels.arena;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.domain.ArenaPlan;
import net.bowlmc.duels.domain.Box;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.TextFile;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BlockVector;
import org.bukkit.util.BoundingBox;

/** Las arenas: construirlas, prestarlas y dejarlas como estaban. Hilo principal. */
public final class Arenas {
    private static final int FLOOR_Y = 64;
    /** Lo que se espera a que se carguen las entidades de los chunks antes de limpiar. */
    private static final int ENTITY_WAIT = 100;

    private final Plugin plugin;
    private final Logger logger;
    private final DataThread data;
    private final Supplier<DuelsConfig> config;
    private final World world;
    private final Path file;
    private final Path folder;
    private final Map<String, Arena> arenas = new TreeMap<>();
    private final BlockJobs jobs;
    private Runnable onFree = () -> { };
    private String exit;

    public Arenas(Plugin plugin, DataThread data, Supplier<DuelsConfig> config) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.data = data;
        this.config = config;
        this.world = VoidWorld.open(config.get().world());
        this.file = plugin.getDataFolder().toPath().resolve("arenas.yml");
        this.folder = plugin.getDataFolder().toPath().resolve("arenas");
        this.jobs = new BlockJobs(() -> config.get().blocksPerTick());
        load();
    }

    /** Se llama cada vez que una arena queda libre. */
    public void onFree(Runnable listener) {
        this.onFree = listener;
    }

    public World world() {
        return world;
    }

    public Collection<Arena> all() {
        return List.copyOf(arenas.values());
    }

    public Arena get(String name) {
        return arenas.get(name.toLowerCase(java.util.Locale.ROOT));
    }

    // archivo

    private void load() {
        YamlConfiguration y = TextFile.read(file);
        exit = y.getString("exit");
        ConfigurationSection all = y.getConfigurationSection("arenas");
        if (all == null) {
            return;
        }
        for (String name : all.getKeys(false)) {
            ConfigurationSection c = all.getConfigurationSection(name);
            List<Integer> b = c.getIntegerList("box");
            if (b.size() != 6) {
                logger.severe("La arena " + name + " esta mal escrita en arenas.yml y no se usa.");
                continue;
            }
            Arena a = new Arena(name, c.getString("theme", ""), c.getInt("slot"),
                    new Box(b.get(0), b.get(1), b.get(2), b.get(3), b.get(4), b.get(5)),
                    new Arena.Spawn[] {spawn(c, "spawn1"), spawn(c, "spawn2")}, c.getBoolean("editing"));
            arenas.put(name, a);
            Path nbt = template(a);
            if (Files.exists(nbt)) {
                try {
                    a.template = ArenaTemplate.of(Bukkit.getStructureManager().loadStructure(nbt.toFile()), a.box);
                } catch (IOException | RuntimeException e) {
                    logger.log(Level.SEVERE, "No se pudo leer la plantilla " + nbt, e);
                }
            }
            if (a.template == null) {
                logger.warning("La arena " + name + " no tiene plantilla valida: no se usa hasta guardarla con"
                        + " /duel arena guardar " + name);
            } else if (!a.editing) {
                a.state = Arena.State.FREE;
            }
        }
    }

    private static Arena.Spawn spawn(ConfigurationSection c, String key) {
        return new Arena.Spawn(c.getDouble(key + ".x"), c.getDouble(key + ".y"), c.getDouble(key + ".z"),
                (float) c.getDouble(key + ".yaw"));
    }

    private Path template(Arena a) {
        return folder.resolve(a.name + ".nbt");
    }

    private void write() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("Lo escribe el plugin. Las arenas se cambian con /duel arena."));
        y.set("exit", exit);
        for (Arena a : arenas.values()) {
            String k = "arenas." + a.name + ".";
            y.set(k + "theme", a.theme);
            y.set(k + "slot", a.slot);
            y.set(k + "editing", a.editing);
            y.set(k + "box", List.of(a.box.minX(), a.box.minY(), a.box.minZ(), a.box.maxX(), a.box.maxY(),
                    a.box.maxZ()));
            for (int i = 0; i < 2; i++) {
                String s = k + "spawn" + (i + 1) + ".";
                y.set(s + "x", a.spawns[i].x());
                y.set(s + "y", a.spawns[i].y());
                y.set(s + "z", a.spawns[i].z());
                y.set(s + "yaw", (double) a.spawns[i].yaw());
            }
        }
        String text = y.saveToString();
        data.run(() -> TextFile.write(file, text));
    }

    // sitio de salida para quien no tiene a donde volver

    public void setExit(Location l) {
        exit = String.join(";", l.getWorld().getName(), String.valueOf(l.getX()), String.valueOf(l.getY()),
                String.valueOf(l.getZ()), String.valueOf(l.getYaw()));
        write();
    }

    public Location exit() {
        if (exit != null) {
            String[] t = exit.split(";");
            World w = Bukkit.getWorld(t[0]);
            if (w != null) {
                return new Location(w, Double.parseDouble(t[1]), Double.parseDouble(t[2]), Double.parseDouble(t[3]),
                        Float.parseFloat(t[4]), 0);
            }
        }
        return Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    // prestar y limpiar

    /** Reserva una arena libre al azar, para que no salga siempre la misma. Null si no hay. */
    public Arena reserve() {
        List<Arena> free = arenas.values().stream().filter(a -> a.state == Arena.State.FREE).toList();
        if (free.isEmpty()) {
            return null;
        }
        Arena a = free.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(free.size()));
        a.state = Arena.State.BUSY;
        return a;
    }

    public boolean anyUsable() {
        return arenas.values().stream().anyMatch(a -> a.state != Arena.State.CLOSED);
    }

    /** La arena no se llego a usar. */
    public void release(Arena a) {
        a.state = Arena.State.FREE;
        dropChunks(a);
        onFree.run();
    }

    /** Carga sus chunks sin parar el servidor, los mantiene cargados y avisa. */
    public void loadChunks(Arena a, Runnable then) {
        List<CompletableFuture<Chunk>> all = new ArrayList<>();
        eachChunk(a, (x, z) -> all.add(world.getChunkAtAsync(x, z).thenApply(c -> {
            c.addPluginChunkTicket(plugin);
            return c;
        })));
        CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).whenComplete((v, e) -> {
            if (e != null) {
                logger.log(Level.SEVERE, "No se pudo cargar la arena " + a.name, e);
            }
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, then);
            }
        });
    }

    private void dropChunks(Arena a) {
        eachChunk(a, (x, z) -> world.removePluginChunkTicket(x, z, plugin));
    }

    private interface ChunkUse {
        void at(int x, int z);
    }

    private static void eachChunk(Arena a, ChunkUse use) {
        for (int x = a.box.minX() >> 4; x <= a.box.maxX() >> 4; x++) {
            for (int z = a.box.minZ() >> 4; z <= a.box.maxZ() >> 4; z++) {
                use.at(x, z);
            }
        }
    }

    /**
     * Al arrancar se repasan todas: tras una caida, el mundo puede haberse guardado a mitad de un duelo o sin la arena
     * recien construida.
     */
    public void cleanAll() {
        arenas.values().stream().filter(a -> a.state == Arena.State.FREE).toList().forEach(this::clean);
    }

    /** Quita lo que sobra y repone los bloques. Al acabar queda libre. */
    public void clean(Arena a) {
        a.state = Arena.State.CLEANING;
        a.forgetPlaced();
        loadChunks(a, () -> waitEntities(a, 0));
    }

    private void waitEntities(Arena a, int waited) {
        boolean[] ready = {true};
        eachChunk(a, (x, z) -> ready[0] &= world.getChunkAt(x, z).isEntitiesLoaded());
        if (!ready[0] && waited < ENTITY_WAIT) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> waitEntities(a, waited + 5), 5L);
            return;
        }
        sweep(a);
        jobs.add(a.template.size(), i -> a.template.fix(world, i), changed -> {
            // Lo que haya caido mientras se limpiaba.
            sweep(a);
            a.state = Arena.State.FREE;
            dropChunks(a);
            onFree.run();
        });
    }

    /** Todo menos los jugadores y la decoracion. */
    private void sweep(Arena a) {
        for (Entity e : entities(a)) {
            if (!(e instanceof Player) && !isDecoration(e)) {
                e.remove();
            }
        }
    }

    public Collection<Entity> entities(Arena a) {
        return world.getNearbyEntities(new BoundingBox(a.box.minX() - 1.0, a.box.minY() - 8.0, a.box.minZ() - 1.0,
                a.box.maxX() + 2.0, a.box.maxY() + 8.0, a.box.maxZ() + 2.0));
    }

    public static boolean isDecoration(Entity e) {
        return e instanceof ArmorStand || e instanceof Hanging || e instanceof Display || e instanceof Interaction;
    }

    public void tick() {
        jobs.tick();
    }

    // construir

    /** Construye una arena nueva con ese tema y la abre. */
    public void build(String name, String themeName, DuelsConfig.Theme theme, Consumer<Arena> done) {
        ArenaPlan plan = config.get().plan();
        int slot = 0;
        while (used(slot)) {
            slot++;
        }
        Box box = Box.of(slot * config.get().spacing(), FLOOR_Y, 0, plan.sizeX(), plan.sizeY(), plan.sizeZ());
        double y = FLOOR_Y + ArenaPlan.FLOOR_LAYERS;
        Arena a = new Arena(name, themeName, slot, box, new Arena.Spawn[] {
            new Arena.Spawn(box.minX() + plan.spawnX(), y, box.minZ() + plan.spawnZ(0), 0f),
            new Arena.Spawn(box.minX() + plan.spawnX(), y, box.minZ() + plan.spawnZ(1), 180f)}, true);
        arenas.put(name, a);
        write();
        loadChunks(a, () -> {
            paintBiome(box, theme.biome());
            jobs.add(box.volume(), i -> paint(plan, theme, box, i), changed -> save(a, () -> done.accept(a)));
        });
    }

    /** La separacion o el tamano pueden haber cambiado desde que se hizo otra: manda el sitio que ocupa. */
    private boolean used(int slot) {
        int from = slot * config.get().spacing();
        int to = from + config.get().plan().sizeX();
        return arenas.values().stream().anyMatch(a -> a.slot == slot
                || from <= a.box.maxX() + 32 && to + 32 >= a.box.minX());
    }

    private boolean paint(ArenaPlan plan, DuelsConfig.Theme t, Box box, int i) {
        int x = box.dx(i);
        int y = box.dy(i);
        int z = box.dz(i);
        List<Material> from = switch (plan.at(x, y, z)) {
            case AIR -> List.of(Material.AIR);
            case BASE -> t.base();
            case FLOOR -> t.floor();
            case WALL -> t.wall();
            case TRIM -> t.trim();
            case LIGHT -> t.light();
            case COLUMN -> t.column();
            case PLANT -> t.plants().isEmpty() ? List.of(Material.AIR) : t.plants();
            case BARRIER -> List.of(Material.BARRIER);
        };
        BlockData want = from.get(plan.noise(x, z, y) % from.size()).createBlockData();
        var block = world.getBlockAt(box.minX() + x, box.minY() + y, box.minZ() + z);
        if (block.getBlockData().equals(want)) {
            return false;
        }
        block.setBlockData(want, false);
        return true;
    }

    private void paintBiome(Box box, String name) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(java.util.Locale.ROOT));
        Biome biome = key == null ? null : Registry.BIOME.get(key);
        if (biome == null) {
            logger.warning("No existe el bioma " + name);
            return;
        }
        for (int x = box.minX(); x <= box.maxX() + 3; x += 4) {
            for (int y = box.minY(); y <= box.maxY() + 3; y += 4) {
                for (int z = box.minZ(); z <= box.maxZ() + 3; z += 4) {
                    world.setBiome(x, y, z, biome);
                }
            }
        }
    }

    /** Apunta como esta construida ahora y la abre. */
    public void save(Arena a, Runnable done) {
        loadChunks(a, () -> {
            var s = Bukkit.getStructureManager().createStructure();
            s.fill(new Location(world, a.box.minX(), a.box.minY(), a.box.minZ()),
                    new BlockVector(a.box.sizeX(), a.box.sizeY(), a.box.sizeZ()), false);
            ArenaTemplate t = ArenaTemplate.of(s, a.box);
            Path nbt = template(a);
            data.run(() -> {
                try {
                    Files.createDirectories(folder);
                    Bukkit.getStructureManager().saveStructure(nbt.toFile(), s);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return null;
            }, ok -> {
                a.template = t;
                a.editing = false;
                write();
                release(a);
                done.run();
            }, () -> logger.severe("La arena " + a.name + " no se ha podido guardar y sigue cerrada."));
        });
    }

    /** La cierra para retocarla. Devuelve false si se esta usando. */
    public boolean edit(Arena a) {
        if (a.state == Arena.State.BUSY || a.state == Arena.State.CLEANING) {
            return false;
        }
        a.state = Arena.State.CLOSED;
        a.editing = true;
        write();
        return true;
    }

    public void setSpawn(Arena a, int side, Location l) {
        a.spawns[side] = new Arena.Spawn(l.getX(), l.getY(), l.getZ(), l.getYaw());
        write();
    }

    /** La quita y deja el sitio vacio. Devuelve false si se esta usando. */
    public boolean delete(Arena a) {
        if (!edit(a)) {
            return false;
        }
        arenas.remove(a.name);
        write();
        data.run(() -> {
            try {
                Files.deleteIfExists(template(a));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        loadChunks(a, () -> {
            sweep(a);
            BlockData air = Material.AIR.createBlockData();
            jobs.add(a.box.volume(), i -> {
                var b = world.getBlockAt(a.box.minX() + a.box.dx(i), a.box.minY() + a.box.dy(i),
                        a.box.minZ() + a.box.dz(i));
                boolean change = !b.isEmpty();
                if (change) {
                    b.setBlockData(air, false);
                }
                return change;
            }, changed -> dropChunks(a));
        });
        return true;
    }
}
