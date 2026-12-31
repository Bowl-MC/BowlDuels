package net.bowlmc.duels.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import net.bowlmc.duels.storage.DataThread;

/** Una linea por duelo en duels.log, para reclamaciones. */
final class DuelLog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path file;
    private final DataThread data;

    DuelLog(Path file, DataThread data) {
        this.file = file;
        this.data = data;
    }

    void done(Duel d) {
        String line = "[" + LocalDateTime.now().format(TIME) + "] #" + d.id + " " + side(d.sides[0]) + " vs "
                + side(d.sides[1]) + " | " + (d.own() ? "inventario propio" : "kit " + d.terms.kit().name())
                + " | apuesta " + d.terms.bet() + " | arena " + d.arena.name() + " | "
                + (d.winner < 0 ? "sin ganador" : "gana " + d.sides[d.winner].name) + " (" + d.reason + ")"
                + System.lineSeparator();
        data.run(() -> {
            try {
                Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static String side(Duel.Side s) {
        return s.name + " (" + s.id + ")";
    }
}
