package net.bowlmc.duels.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import net.bowlmc.duels.domain.Amounts;
import net.bowlmc.duels.domain.ArenaPlan;
import net.bowlmc.kit.config.Limits;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/** config.yml ya leido y con los numeros dentro de sus limites. */
public record DuelsConfig(long requestMillis, long combatMillis, int countdownSeconds, long endMillis,
        long limitMillis, Set<String> commands, Set<String> closedWorlds, boolean bets, long minBet, long maxBet,
        long betLockMillis, int betCountdownSeconds, boolean ownInventory, Set<Material> ownPlace, boolean kitPlace,
        String world, ArenaPlan plan, int spacing, int blocksPerTick, int keepDays, Map<String, Theme> themes) {

    /** Un diseno de arena: de que es cada parte. */
    public record Theme(String biome, List<Material> base, List<Material> floor, List<Material> wall,
            List<Material> trim, List<Material> light, List<Material> column, List<Material> plants) {
    }

    public static DuelsConfig from(ConfigurationSection c, Logger logger) {
        Limits n = new Limits(c, logger);
        return new DuelsConfig(
                n.integer("requests.expire-seconds", 60, 10, 600) * 1000L,
                n.integer("requests.combat-seconds", 15, 0, 120) * 1000L,
                n.integer("duel.countdown-seconds", 5, 1, 30),
                n.integer("duel.end-seconds", 3, 0, 15) * 1000L,
                n.integer("duel.limit-minutes", 0, 0, 1440) * 60_000L,
                lower(c.getStringList("duel.allowed-commands")),
                Set.copyOf(c.getStringList("requests.closed-worlds")),
                c.getBoolean("bets.enabled"),
                n.number("bets.min", 1, 1, Amounts.MAX),
                n.number("bets.max", Amounts.MAX, 1, Amounts.MAX),
                n.integer("bets.lock-seconds", 3, 1, 30) * 1000L,
                n.integer("bets.countdown-seconds", 5, 1, 30),
                c.getBoolean("own-inventory.enabled"),
                Set.copyOf(materials(c, "own-inventory.placeable", logger)),
                c.getBoolean("duel.kit-blocks"),
                c.getString("arenas.world", "duels"),
                new ArenaPlan(n.integer("arenas.width", 20, 8, 100), n.integer("arenas.length", 50, 16, 150),
                        n.integer("arenas.wall-height", 6, 3, 30), n.integer("arenas.height", 16, 6, 60)),
                n.integer("arenas.spacing", 128, 64, 1024),
                n.integer("arenas.blocks-per-tick", 4000, 200, 50_000),
                n.integer("keep-days", 30, 7, 3650),
                themes(c.getConfigurationSection("themes"), logger));
    }

    private static Set<String> lower(List<String> in) {
        return in.stream().map(s -> s.toLowerCase(Locale.ROOT).replaceFirst("^/", "")).collect(Collectors.toSet());
    }

    private static Map<String, Theme> themes(ConfigurationSection c, Logger logger) {
        Map<String, Theme> out = new LinkedHashMap<>();
        if (c == null) {
            return out;
        }
        for (String name : c.getKeys(false)) {
            ConfigurationSection t = c.getConfigurationSection(name);
            if (t == null) {
                continue;
            }
            out.put(name.toLowerCase(Locale.ROOT), new Theme(t.getString("biome", "plains"),
                    some(t, "base", Material.BEDROCK, logger), some(t, "floor", Material.STONE, logger),
                    some(t, "wall", Material.STONE_BRICKS, logger), some(t, "trim", Material.STONE_BRICKS, logger),
                    some(t, "light", Material.GLOWSTONE, logger), some(t, "column", Material.STONE_BRICKS, logger),
                    materials(t, "plants", logger)));
        }
        return out;
    }

    private static List<Material> some(ConfigurationSection c, String key, Material otherwise, Logger logger) {
        List<Material> found = materials(c, key, logger);
        return found.isEmpty() ? List.of(otherwise) : found;
    }

    private static List<Material> materials(ConfigurationSection c, String key, Logger logger) {
        List<Material> out = new ArrayList<>();
        Set<String> bad = new HashSet<>();
        for (String name : c.getStringList(key)) {
            Material m = Material.matchMaterial(name);
            if (m == null || !m.isBlock() && !m.isItem()) {
                bad.add(name);
            } else {
                out.add(m);
            }
        }
        if (!bad.isEmpty()) {
            logger.warning("config: no existen estos bloques en " + key + ": " + bad);
        }
        return out;
    }
}
