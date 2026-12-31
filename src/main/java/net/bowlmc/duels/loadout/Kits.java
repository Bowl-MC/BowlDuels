package net.bowlmc.duels.loadout;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.bowlmc.duels.domain.KitNames;
import net.bowlmc.duels.player.Items;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.TextFile;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** kits.yml. El orden del archivo es el del menu. */
public final class Kits {
    /** Los que caben en el menu junto al inventario propio. */
    public static final int MAX = 20;
    /** Con esta clave estan los nombres entre los textos, para que {@code <kit>} salga con sus colores. */
    public static final String TEXT_KEY = "kit-name.";

    private final Path file;
    private final DataThread data;
    private final Logger logger;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    private Runnable onChange = () -> { };

    public Kits(Path file, DataThread data, Logger logger) {
        this.file = file;
        this.data = data;
        this.logger = logger;
        ConfigurationSection all = TextFile.read(file).getConfigurationSection("kits");
        if (all == null) {
            return;
        }
        for (String id : all.getKeys(false)) {
            try {
                ItemStack[] items = ItemStack.deserializeItemsFromBytes(
                        Base64.getDecoder().decode(all.getString(id + ".items", "")));
                kits.put(key(id), new Kit(id, shownName(id, all.getString(id + ".name")), icon(id, all),
                        Items.copy(items)));
            } catch (RuntimeException e) {
                throw new IllegalStateException("El kit " + id + " de " + file + " esta danado", e);
            }
        }
        logger.log(Level.INFO, "Kits: {0}", kits.size());
    }

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }

    /** Los archivos de antes no llevan nombre: se ve el identificador, sin guiones bajos. */
    static String shownName(String id, String saved) {
        return saved != null && !KitNames.blank(saved) ? saved : id.replace('_', ' ');
    }

    /** El objeto guardado o, si no hay (archivos de antes) o no se puede leer, el material. */
    private ItemStack icon(String id, ConfigurationSection all) {
        String item = all.getString(id + ".icon-item", "");
        if (!item.isBlank()) {
            try {
                return Icons.clean(ItemStack.deserializeBytes(Base64.getDecoder().decode(item.strip())));
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "No se puede leer icon-item del kit " + id + " y se usa icon", e);
            }
        }
        Material m = Material.matchMaterial(all.getString(id + ".icon", ""));
        return new ItemStack(m == null || m.isAir() || !m.isItem() ? Material.IRON_SWORD : m);
    }

    public void onChange(Runnable listener) {
        this.onChange = listener;
    }

    public List<Kit> all() {
        return new ArrayList<>(kits.values());
    }

    public Kit get(String id) {
        return id == null ? null : kits.get(key(id));
    }

    /** Por identificador o por lo que se lee de su nombre, sin mirar colores, tildes ni mayusculas. */
    public Kit find(String typed) {
        Kit exact = get(typed.strip());
        if (exact != null) {
            return exact;
        }
        String id = KitNames.id(typed);
        // Un nombre solo de simbolos no tiene letras que comparar: se mira tal cual.
        String shown = KitNames.plain(typed);
        return kits.values().stream().filter(k -> id.isEmpty() ? KitNames.plain(k.name()).equals(shown)
                : key(k.id()).equals(id) || KitNames.id(k.name()).equals(id)).findFirst().orElse(null);
    }

    /** Identificador para un kit nuevo. Si el nombre es solo de simbolos, "kit" con el primer numero libre. */
    public String newId(String name) {
        String id = KitNames.id(name);
        for (int n = 1; id.isEmpty(); n++) {
            id = kits.containsKey("kit_" + n) ? "" : "kit_" + n;
        }
        return id;
    }

    /** Los nombres, para juntarlos con los textos del plugin. */
    public Map<String, String> texts() {
        Map<String, String> out = new HashMap<>();
        // Entre <cmd> no se pasa a small caps: se ve como lo escribio el dueno.
        kits.values().forEach(k -> out.put(TEXT_KEY + k.id(),
                "<cmd>" + KitNames.closed(k.name()).replaceAll("</?cmd>", "") + "</cmd>"));
        return out;
    }

    public void put(Kit kit) {
        kits.put(key(kit.id()), kit);
        write();
    }

    public void remove(Kit kit) {
        kits.remove(key(kit.id()));
        write();
    }

    private void write() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().width(Integer.MAX_VALUE);
        y.options().setHeader(List.of("Lo escribe el plugin. Los kits se cambian con /duel kit."));
        for (Kit k : kits.values()) {
            String at = "kits." + k.id();
            y.set(at + ".name", k.name());
            // Lo leen las versiones de antes.
            y.set(at + ".icon", k.icon().getType().getKey().toString());
            y.set(at + ".icon-item", Base64.getEncoder().encodeToString(k.icon().serializeAsBytes()));
            y.set(at + ".items", Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(k.items())));
        }
        String text = y.saveToString();
        data.run(() -> TextFile.write(file, text));
        onChange.run();
    }
}
