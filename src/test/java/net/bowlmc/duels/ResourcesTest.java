package net.bowlmc.duels;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.kit.text.MessageFiles;
import net.bowlmc.kit.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResourcesTest {
    @TempDir
    Path folder;

    private static YamlConfiguration yaml(String name) throws Exception {
        try (var in = ResourcesTest.class.getResourceAsStream(name)) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static Set<String> keys(YamlConfiguration y) {
        return y.getKeys(true).stream().filter(y::isString).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> placeholders(String text) {
        return Pattern.compile("(?<!\\\\)<([a-z]+)>").matcher(text).results().map(r -> r.group(1))
                .filter(t -> Set.of("player", "kit", "bet", "seconds", "count", "balance", "min", "max", "pot", "stake",
                        "position", "arena", "theme", "state", "list", "name", "id", "won", "lost",
                        "page", "pages", "step").contains(t))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void bothLanguagesHaveTheSameKeysAndValues() throws Exception {
        YamlConfiguration es = yaml("/messages_es.yml");
        YamlConfiguration en = yaml("/messages_en.yml");
        assertThat(keys(en)).isEqualTo(keys(es)).isNotEmpty();
        for (String k : keys(es)) {
            assertThat(placeholders(en.getString(k))).as(k).isEqualTo(placeholders(es.getString(k)));
        }
    }

    /** Cada texto que pide el codigo existe, tambien los que se forman a trozos. */
    @Test
    void everyKeyInTheCodeExists() throws Exception {
        YamlConfiguration es = yaml("/messages_es.yml");
        Set<String> wanted = new HashSet<>(Set.of("license.blocked"));
        Pattern key = Pattern.compile("\"((?:error|request|bet|queue|cancel|fight|end|prizes|menu|command|admin|word)"
                + "\\.[a-z0-9.-]*[a-z0-9])\"");
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                key.matcher(Files.readString(p)).results().forEach(r -> wanted.add(r.group(1)));
            }
        }
        for (String why : Set.of("busy", "combat", "state", "world", "pvp")) {
            wanted.add("error." + why);
            wanted.add("error.other-" + why);
            wanted.add("cancel.bet-" + (why.equals("busy") ? "by" : why));
        }
        for (String why : Set.of("limit", "staff", "network", "shutdown")) {
            wanted.add("end.reason-" + why);
        }
        for (String side : Set.of("won", "lost")) {
            wanted.addAll(Set.of("end." + side + "-chat", "end." + side + "-bet"));
        }
        wanted.addAll(Set.of("end.draw-bet", "end.lost-items"));
        wanted.addAll(Set.of("menu.back", "menu.back-lore", "menu.mine-lore", "menu.fun-lore", "menu.stake-lore"));
        for (String what : Set.of("weapons", "armor", "totems", "apples")) {
            wanted.add("menu.has-" + what);
        }
        assertThat(wanted.stream().filter(k -> !es.isString(k) && !es.isConfigurationSection(k)
                && !k.startsWith("bets."))).isEmpty();
    }

    @Test
    void duelsHaveNoTimeLimitUnlessOneIsSet() throws Exception {
        YamlConfiguration c = yaml("/config.yml");
        // Los materiales necesitan el registro del servidor.
        c.set("themes", null);
        c.set("own-inventory.placeable", null);
        assertThat(DuelsConfig.from(c, Logger.getAnonymousLogger()).limitMillis()).isZero();
        c.set("duel.limit-minutes", 15);
        assertThat(DuelsConfig.from(c, Logger.getAnonymousLogger()).limitMillis()).isEqualTo(900_000);
    }

    @Test
    void commandsStayReadableInSmallCaps() {
        Messages m = new Messages(MessageFiles.load(folder, n -> getClass().getResourceAsStream("/" + n), "es",
                Logger.getAnonymousLogger()), Logger.getAnonymousLogger(), Map.of(), true);
        assertThat(m.text("word.cancel")).isEqualTo("cancelar");
        assertThat(m.numbered("command.guide", Map.of()).stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).toList())
                .anySatisfy(l -> assertThat(l).contains("/duel <jugador>"))
                .anySatisfy(l -> assertThat(l).contains("/duel rendirse"));
        assertThat(PlainTextComponentSerializer.plainText().serialize(m.component("end.won.title", Map.of())))
                .doesNotContain("Victoria");
    }
}
