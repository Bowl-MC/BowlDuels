package net.bowlmc.duels.player;

import java.util.ArrayList;
import java.util.List;
import net.bowlmc.duels.domain.Snapshot;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Leer y poner el estado de un jugador. */
public final class Bodies {
    /** Lo mas que se sube a alguien si donde estaba ahora hay bloques. */
    private static final int MAX_CLIMB = 30;

    private Bodies() {
    }

    public static Snapshot read(Player p) {
        // Lo del cursor y la mesa de 2x2 vuelve al inventario.
        p.closeInventory();
        Location l = p.getLocation();
        List<Snapshot.Effect> effects = new ArrayList<>();
        for (PotionEffect e : p.getActivePotionEffects()) {
            effects.add(new Snapshot.Effect(e.getType().getKey().toString(), e.getDuration(), e.getAmplifier(),
                    e.isAmbient(), e.hasParticles(), e.hasIcon()));
        }
        return new Snapshot(ItemStack.serializeItemsAsBytes(p.getInventory().getContents()),
                p.getInventory().getHeldItemSlot(),
                new Snapshot.Place(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()),
                new Snapshot.Vitals(p.getHealth(), p.getAbsorptionAmount(), p.getFoodLevel(), p.getSaturation(),
                        p.getExhaustion(), p.getLevel(), p.getExp(), p.getTotalExperience(), p.getFireTicks(),
                        p.getFreezeTicks(), p.getRemainingAir(), p.getFallDistance(), p.getGameMode().name(),
                        p.getAllowFlight(), p.isFlying(), p.isInvulnerable()),
                List.copyOf(effects));
    }

    public static ItemStack[] items(Snapshot s) {
        ItemStack[] items = ItemStack.deserializeItemsFromBytes(s.items());
        for (int i = 0; i < items.length; i++) {
            items[i] = items[i] == null || items[i].isEmpty() ? null : items[i];
        }
        return items;
    }

    /** Todos empiezan igual: vida y comida llenas y sin efectos. */
    public static void ready(Player p) {
        p.setGameMode(GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setGliding(false);
        p.setInvulnerable(false);
        clearEffects(p);
        p.setAbsorptionAmount(0);
        p.setHealth(maxHealth(p));
        p.setFoodLevel(20);
        p.setSaturation(5f);
        p.setExhaustion(0f);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0f);
        p.setRemainingAir(p.getMaximumAir());
    }

    /** Quita la espera de uso (la sombra blanca) de todo lo que lleva y de lo que se gasta. */
    public static void noWaits(Player p) {
        for (Material m : List.of(Material.ENDER_PEARL, Material.SHIELD, Material.WIND_CHARGE)) {
            p.setCooldown(m, 0);
        }
        for (ItemStack item : Items.present(p.getInventory().getContents())) {
            p.setCooldown(item, 0);
        }
    }

    /** Vida, comida, experiencia, efectos y modo de juego de antes. El inventario y el sitio van aparte. */
    public static void restoreVitals(Player p, Snapshot s) {
        Snapshot.Vitals v = s.vitals();
        p.setGameMode(GameMode.valueOf(v.gameMode()));
        p.setAllowFlight(v.allowFlight());
        p.setFlying(v.allowFlight() && v.flying());
        p.setInvulnerable(v.invulnerable());
        clearEffects(p);
        for (Snapshot.Effect e : s.effects()) {
            PotionEffectType type = Registry.EFFECT.get(NamespacedKey.fromString(e.type()));
            if (type != null) {
                p.addPotionEffect(new PotionEffect(type, e.duration(), e.amplifier(), e.ambient(), e.particles(),
                        e.icon()));
            }
        }
        p.setAbsorptionAmount(Math.min(v.absorption(), value(p, Attribute.MAX_ABSORPTION)));
        // Nunca 0: al volver con menos vida maxima que antes no se puede morir.
        p.setHealth(Math.clamp(v.health(), 0.5, maxHealth(p)));
        p.setFoodLevel(v.food());
        p.setSaturation(v.saturation());
        p.setExhaustion(v.exhaustion());
        p.setTotalExperience(v.totalExperience());
        p.setLevel(v.level());
        p.setExp(v.progress());
        p.setFireTicks(v.fireTicks());
        p.setFreezeTicks(v.freezeTicks());
        p.setRemainingAir(v.air());
        p.getInventory().setHeldItemSlot(s.heldSlot());
    }

    private static void clearEffects(Player p) {
        for (PotionEffect e : p.getActivePotionEffects()) {
            p.removePotionEffect(e.getType());
        }
    }

    public static double maxHealth(Player p) {
        return value(p, Attribute.MAX_HEALTH);
    }

    private static double value(Player p, Attribute a) {
        var at = p.getAttribute(a);
        return at == null ? 0 : at.getValue();
    }

    /** El sitio guardado, o null si ese mundo ya no esta. Si ahora hay bloques, el primer hueco por encima. */
    public static Location location(Snapshot.Place place) {
        World w = Bukkit.getWorld(place.world());
        if (w == null) {
            return null;
        }
        Location l = new Location(w, place.x(), place.y(), place.z(), place.yaw(), place.pitch());
        for (int i = 0; i < MAX_CLIMB && !fits(l); i++) {
            l.setY(Math.floor(l.getY()) + 1);
        }
        return l;
    }

    private static boolean fits(Location l) {
        Block feet = l.getBlock();
        // Una losa o una alfombra ocupan solo parte del bloque.
        return !feet.getType().isOccluding() && !feet.getRelative(0, 1, 0).getType().isOccluding();
    }

    /** Teletransporte entre mundos. Devuelve false si algo lo impide. */
    public static boolean move(Player p, Location to) {
        p.leaveVehicle();
        // Con algo montado encima (el nombre flotante de otro plugin) no se puede cambiar de mundo.
        p.eject();
        p.setVelocity(new org.bukkit.util.Vector());
        return p.teleport(to);
    }
}
