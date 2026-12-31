package net.bowlmc.duels.command;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.bowlmc.duels.arena.Arena;
import net.bowlmc.duels.arena.Arenas;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.domain.KitNames;
import net.bowlmc.duels.loadout.Icons;
import net.bowlmc.duels.loadout.Kit;
import net.bowlmc.duels.loadout.Kits;
import net.bowlmc.duels.player.Items;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Kits y arenas. */
public final class AdminCommand {
    private static final String NAME = "[A-Za-z0-9_-]{1,24}";
    private static final List<String> KIT = List.of("guardar", "nombre", "icono", "cargar", "borrar", "lista");
    private static final List<String> ARENA = List.of("crear", "crear-todas", "editar", "guardar", "salida1",
            "salida2", "borrar", "lista");

    private final Messages messages;
    private final Kits kits;
    private final Arenas arenas;
    private final Supplier<DuelsConfig> config;

    public AdminCommand(Messages messages, Kits kits, Arenas arenas, Supplier<DuelsConfig> config) {
        this.messages = messages;
        this.kits = kits;
        this.arenas = arenas;
        this.config = config;
    }

    void run(Player p, String sub, String[] args) {
        String what = args.length == 0 ? "lista" : args[0].toLowerCase(Locale.ROOT);
        String name = args.length < 2 ? null : args[1];
        if (sub.equals("salida")) {
            if (p.getWorld().equals(arenas.world())) {
                say(p, "admin.exit-inside");
            } else {
                arenas.setExit(p.getLocation());
                say(p, "admin.exit-set");
            }
        } else if (what.equals("lista") || !(sub.equals("kit") ? KIT : ARENA).contains(what)
                || name == null && !what.equals("crear-todas")) {
            if (sub.equals("kit")) {
                listKits(p);
            } else {
                listArenas(p);
            }
        } else if (sub.equals("kit")) {
            kit(p, what, Arrays.copyOfRange(args, 1, args.length));
        } else {
            arena(p, what, name, args.length > 2 ? args[2] : null);
        }
    }

    private void say(Player p, String key, String... args) {
        Map<String, String> map = new java.util.HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            map.put(args[i], args[i + 1]);
        }
        messages.send(p, key, map);
    }

    // kits

    private void listKits(Player p) {
        say(p, "admin.kits-title", "count", String.valueOf(kits.all().size()));
        kits.all().forEach(k -> p.sendMessage(messages.plain("admin.kit-line", Map.of("kit", k.id(), "id", k.id()))));
        messages.numbered("command.kit-guide", Map.of()).forEach(p::sendMessage);
    }

    /** {@code rest} es todo lo que va detras de la orden: los nombres pueden llevar espacios. */
    private void kit(Player p, String what, String[] rest) {
        String typed = String.join(" ", rest);
        if (what.equals("guardar")) {
            saveKit(p, typed);
            return;
        }
        // Al cambiar el nombre, el kit va por delante del nombre nuevo.
        int words = what.equals("nombre") ? kitWords(rest) : rest.length;
        Kit kit = words == 0 ? null : kits.find(String.join(" ", Arrays.copyOf(rest, words)));
        if (kit == null) {
            say(p, "admin.kit-unknown", "kit", what.equals("nombre") ? rest[0] : typed);
            return;
        }
        switch (what) {
            case "borrar" -> {
                say(p, "admin.kit-deleted", "kit", kit.id());
                kits.remove(kit);
            }
            case "nombre" -> rename(p, kit, String.join(" ", Arrays.copyOfRange(rest, words, rest.length)));
            case "icono" -> {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.isEmpty()) {
                    say(p, "admin.icon-empty");
                } else {
                    kits.put(new Kit(kit.id(), kit.name(), Icons.clean(hand), kit.items()));
                    say(p, "admin.kit-icon", "kit", kit.id());
                }
            }
            default -> {
                // Solo con el inventario vacio: si no, se perderia lo que lleva.
                if (!p.getInventory().isEmpty()) {
                    say(p, "admin.kit-load-full");
                } else {
                    p.getInventory().setContents(Items.copy(kit.items()));
                    say(p, "admin.kit-loaded", "kit", kit.id());
                }
            }
        }
    }

    /**
     * Cuantas palabras del principio nombran un kit. Manda el identificador, que es una sola y lo que sugiere el
     * tabulador. Si no lo es, el nombre visible mas largo que encaje.
     */
    private int kitWords(String[] rest) {
        if (kits.get(rest[0]) != null) {
            return 1;
        }
        for (int n = rest.length; n > 0; n--) {
            if (kits.find(String.join(" ", Arrays.copyOf(rest, n))) != null) {
                return n;
            }
        }
        return 0;
    }

    /** Si el nombre se puede usar para {@code kit} (null si es nuevo). Si no, se le dice. */
    private boolean nameOk(Player p, String name, Kit kit) {
        if (KitNames.blank(name)) {
            say(p, "admin.kit-name-blank");
            return false;
        }
        Kit same = kits.find(KitNames.plain(name));
        if (same != null && (kit == null || !same.id().equals(kit.id()))) {
            say(p, "admin.kit-name-taken", "kit", same.id());
            return false;
        }
        return true;
    }

    private void rename(Player p, Kit kit, String name) {
        if (nameOk(p, name, kit)) {
            kits.put(new Kit(kit.id(), name, kit.icon(), kit.items()));
            say(p, "admin.kit-renamed", "kit", kit.id());
        }
    }

    private void saveKit(Player p, String typed) {
        p.closeInventory();
        ItemStack[] items = Items.copy(p.getInventory().getContents());
        Kit old = kits.find(typed);
        String id = old == null ? KitNames.id(typed) : old.id();
        if (Items.present(items).isEmpty()) {
            say(p, "admin.kit-empty");
        } else if (old != null) {
            // Escrito sin colores, conserva los que tenia.
            boolean keep = KitNames.bare(typed);
            if (keep || nameOk(p, typed, old)) {
                kits.put(new Kit(id, keep ? old.name() : typed, old.icon(), items));
                say(p, "admin.kit-saved", "kit", id);
            }
        } else if (nameOk(p, typed, null)) {
            if (id.isEmpty()) {
                say(p, "admin.kit-name-letters");
            } else if (kits.all().size() >= Kits.MAX) {
                say(p, "admin.kit-max", "max", String.valueOf(Kits.MAX));
            } else {
                kits.put(new Kit(id, typed, Icons.choose(p.getInventory().getItemInMainHand(), items), items));
                say(p, "admin.kit-new", "kit", id, "id", id);
            }
        }
    }

    // arenas

    private void listArenas(Player p) {
        say(p, "admin.arenas", "count", String.valueOf(arenas.all().size()));
        for (Arena a : arenas.all()) {
            p.sendMessage(messages.plain("admin.arena-line", Map.of("arena", a.name(), "theme", a.theme(), "state",
                    messages.text(a.editing() ? "admin.state-editing"
                            : "admin.state-" + a.state().name().toLowerCase(Locale.ROOT)))));
        }
        messages.numbered("command.arena-help", Map.of()).forEach(p::sendMessage);
    }

    private void arena(Player p, String what, String typed, String extra) {
        if (what.equals("crear-todas")) {
            createAll(p);
            return;
        }
        String name = typed.toLowerCase(Locale.ROOT);
        if (what.equals("crear")) {
            create(p, name, extra);
            return;
        }
        Arena a = arenas.get(name);
        if (a == null) {
            say(p, "admin.arena-unknown", "arena", name);
            return;
        }
        switch (what) {
            case "editar" -> {
                if (!arenas.edit(a)) {
                    say(p, "admin.arena-busy", "arena", name);
                    return;
                }
                p.teleport(a.spawn(arenas.world(), 0));
                say(p, "admin.arena-editing", "arena", name);
            }
            case "guardar" -> {
                if (!a.editing()) {
                    say(p, "admin.arena-not-editing", "arena", name);
                    return;
                }
                arenas.save(a, () -> say(p, "admin.arena-saved", "arena", name));
            }
            case "salida1", "salida2" -> {
                Location l = p.getLocation();
                if (!a.editing()) {
                    say(p, "admin.arena-not-editing", "arena", name);
                } else if (!l.getWorld().equals(arenas.world()) || !a.contains(l)) {
                    say(p, "admin.arena-outside", "arena", name);
                } else {
                    arenas.setSpawn(a, what.equals("salida1") ? 0 : 1, l);
                    say(p, "admin.arena-spawn", "arena", name);
                }
            }
            default -> say(p, arenas.delete(a) ? "admin.arena-deleted" : "admin.arena-busy", "arena", name);
        }
    }

    private void create(Player p, String name, String themeName) {
        String key = themeName == null ? "" : themeName.toLowerCase(Locale.ROOT);
        DuelsConfig.Theme theme = config.get().themes().get(key);
        if (!name.matches(NAME)) {
            say(p, "admin.name-bad");
        } else if (arenas.get(name) != null) {
            say(p, "admin.arena-exists", "arena", name);
        } else if (theme == null) {
            say(p, "admin.theme-bad", "list", String.join(", ", config.get().themes().keySet()));
        } else {
            say(p, "admin.arena-building", "arena", name);
            arenas.build(name, key, theme, a -> say(p, "admin.arena-created", "arena", name));
        }
    }

    /** Dos de cada tema, una detras de otra. Las que ya existen se dejan. */
    private void createAll(Player p) {
        Deque<Runnable> todo = new ArrayDeque<>();
        int[] made = {0};
        config.get().themes().forEach((key, theme) -> {
            for (int i = 1; i <= 2; i++) {
                String name = key + i;
                if (arenas.get(name) == null) {
                    todo.add(() -> arenas.build(name, key, theme, a -> {
                        made[0]++;
                        next(p, todo, made);
                    }));
                }
            }
        });
        say(p, "admin.arenas-building", "count", String.valueOf(todo.size()));
        next(p, todo, made);
    }

    private void next(Player p, Deque<Runnable> todo, int[] made) {
        if (todo.isEmpty()) {
            say(p, "admin.arenas-created", "count", String.valueOf(made[0]));
        } else {
            todo.poll().run();
        }
    }

    List<String> complete(String sub, String[] args) {
        List<String> out = new ArrayList<>();
        boolean kit = sub.equals("kit");
        if (!kit && !sub.equals("arena")) {
            return out;
        }
        if (args.length == 1) {
            out.addAll(kit ? KIT : ARENA);
        } else if (args.length == 2) {
            if (kit) {
                kits.all().forEach(k -> out.add(k.id()));
            } else {
                arenas.all().forEach(a -> out.add(a.name()));
            }
        } else if (args.length == 3 && !kit && args[0].equalsIgnoreCase("crear")) {
            out.addAll(config.get().themes().keySet());
        }
        return out;
    }
}
