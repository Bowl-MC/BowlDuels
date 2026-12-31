package net.bowlmc.duels.domain;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lo que se escribe a medias o de otra forma detras de /duel. */
public final class Shortcuts {
    /** Lo que se puede hacer sin preguntar: solo ensenan algo. */
    private static final Map<String, String> HARMLESS = Map.of("premios", "premios", "recoger", "premios", "ayuda",
            "ayuda");

    private Shortcuts() {
    }

    /** Si {@code typed} empieza igual que una sola orden y es inofensiva, cual. Si no, null. */
    public static String guess(String typed, Collection<String> commands) {
        String start = typed.toLowerCase(Locale.ROOT);
        List<String> found = java.util.stream.Stream.concat(commands.stream(), HARMLESS.keySet().stream()).distinct()
                .filter(c -> c.startsWith(start)).toList();
        return start.isEmpty() || found.size() != 1 ? null : HARMLESS.get(found.getFirst());
    }
}
