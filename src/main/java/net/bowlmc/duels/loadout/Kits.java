package net.bowlmc.duels.loadout;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.bowlmc.duels.player.Items;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.TextFile;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** kits.yml. El orden del archivo es el del menu. */
public final class Kits {
    /** Los que caben en el menu. */
    public static final int MAX = 21;

    private final Path file;
    private final DataThread data;
    private final Map<String, Kit> kits = new LinkedHashMap<>();

    public Kits(Path file, DataThread data, Logger logger) {
        this.file = file;
        this.data = data;
        ConfigurationSection all = TextFile.read(file).getConfigurationSection("kits");
        if (all == null) {
            return;
        }
        for (String name : all.getKeys(false)) {
            Material icon = Material.matchMaterial(all.getString(name + ".icon", ""));
            try {
                ItemStack[] items = ItemStack.deserializeItemsFromBytes(
                        Base64.getDecoder().decode(all.getString(name + ".items", "")));
                kits.put(name.toLowerCase(Locale.ROOT), new Kit(name, icon == null ? Material.IRON_SWORD : icon,
                        Items.copy(items)));
            } catch (RuntimeException e) {
                throw new IllegalStateException("El kit " + name + " de " + file + " esta danado", e);
            }
        }
        logger.log(Level.INFO, "Kits: {0}", kits.size());
    }

    public List<Kit> all() {
        return new ArrayList<>(kits.values());
    }

    public Kit get(String name) {
        return name == null ? null : kits.get(name.toLowerCase(Locale.ROOT));
    }

    public void put(Kit kit) {
        kits.put(kit.name().toLowerCase(Locale.ROOT), kit);
        write();
    }

    public void remove(Kit kit) {
        kits.remove(kit.name().toLowerCase(Locale.ROOT));
        write();
    }

    private void write() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().width(Integer.MAX_VALUE);
        y.options().setHeader(List.of("Lo escribe el plugin. Los kits se cambian con /duel kit."));
        for (Kit k : kits.values()) {
            y.set("kits." + k.name() + ".icon", k.icon().getKey().toString());
            y.set("kits." + k.name() + ".items",
                    Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(k.items())));
        }
        String text = y.saveToString();
        data.run(() -> TextFile.write(file, text));
    }
}
