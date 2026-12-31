package net.bowlmc.duels.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * El nombre de un kit tal como lo escribe el dueno: colores con {@code &}, {@code &#RRGGBB} o MiniMessage. Solo puede
 * dar formato: lo demas (clic, hover, insertar...) se quita.
 */
public final class KitNames {
    private static final TagResolver FORMAT = TagResolver.resolver(StandardTags.color(), StandardTags.decorations(),
            StandardTags.gradient(), StandardTags.rainbow(), StandardTags.transition(), StandardTags.reset());
    private static final MiniMessage NAME = MiniMessage.builder().tags(FORMAT).build();
    private static final MiniMessage CLOSED = MiniMessage.builder().tags(FORMAT).strict(true).build();
    /** Lo que MiniMessage sabe hacer y un nombre no debe. */
    private static final MiniMessage REST = MiniMessage.builder().tags(TagResolver.resolver(
            StandardTags.clickEvent(), StandardTags.hoverEvent(), StandardTags.insertion(), StandardTags.font(),
            StandardTags.keybind(), StandardTags.translatable(), StandardTags.translatableFallback(),
            StandardTags.newline(), StandardTags.selector(), StandardTags.score(), StandardTags.nbt())).build();

    /** &#RRGGBB, &x&R&R&G&G&B&B y &a. */
    private static final Pattern CODE = Pattern.compile(
            "[&\u00a7](?:#([0-9a-f]{6})|x((?:[&\u00a7][0-9a-f]){6})|([0-9a-fk-or]))", Pattern.CASE_INSENSITIVE);
    private static final Map<Character, String> CODES = Map.ofEntries(Map.entry('0', "black"),
            Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"), Map.entry('3', "dark_aqua"),
            Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"), Map.entry('6', "gold"),
            Map.entry('7', "gray"), Map.entry('8', "dark_gray"), Map.entry('9', "blue"), Map.entry('a', "green"),
            Map.entry('b', "aqua"), Map.entry('c', "red"), Map.entry('d', "light_purple"), Map.entry('e', "yellow"),
            Map.entry('f', "white"), Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"), Map.entry('o', "italic"),
            Map.entry('r', "reset"));

    private static final String SMALL = "\u1d00\u0299\u1d04\u1d05\u1d07\ua730\u0262\u029c\u026a\u1d0a\u1d0b\u029f\u1d0d"
            + "\u0274\u1d0f\u1d18\u01eb\u0280\ua731\u1d1b\u1d1c\u1d20\u1d21\u028f\u1d22\u0493\ua7af";
    private static final String NORMAL = "abcdefghijklmnopqrstuvwyzfq";

    private KitNames() {
    }

    public static Component component(String typed) {
        Matcher m = CODE.matcher(typed.replaceAll("\\p{Cntrl}", ""));
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String tag;
            if (m.group(1) != null) {
                tag = "<reset><#" + m.group(1) + ">";
            } else if (m.group(2) != null) {
                tag = "<reset><#" + m.group(2).replaceAll("[&\u00a7]", "") + ">";
            } else {
                char c = Character.toLowerCase(m.group(3).charAt(0));
                // Como en el juego: un color quita la negrita y lo demas.
                tag = (Character.digit(c, 16) >= 0 ? "<reset>" : "") + "<" + CODES.get(c) + ">";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(tag));
        }
        return NAME.deserialize(REST.stripTags(m.appendTail(out).toString()).strip());
    }

    /** Lo que se lee, sin colores. */
    public static String plain(String typed) {
        return PlainTextComponentSerializer.plainText().serialize(component(typed)).strip();
    }

    /** El mismo nombre en MiniMessage con todas las etiquetas cerradas, para meterlo dentro de otro texto. */
    public static String closed(String typed) {
        return CLOSED.serialize(component(typed));
    }

    /** Si no lleva ningun color ni formato. */
    public static boolean bare(String typed) {
        return typed.strip().equals(plain(typed));
    }

    /** Si sin los colores no queda nada que leer. */
    public static boolean blank(String typed) {
        return plain(typed).isBlank();
    }

    /** Identificador que sale de lo que se lee: minusculas, numeros y guiones bajos. Vacio si no queda nada. */
    public static String id(String typed) {
        StringBuilder letters = new StringBuilder();
        for (char c : plain(typed).toCharArray()) {
            int small = SMALL.indexOf(c);
            letters.append(small >= 0 ? NORMAL.charAt(small) : c);
        }
        return Normalizer.normalize(letters, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9-]+", "_").replaceAll("^_+|_+$", "");
    }
}
