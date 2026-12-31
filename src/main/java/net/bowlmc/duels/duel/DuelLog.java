package net.bowlmc.duels.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import net.bowlmc.duels.storage.DataThread;

/** Una linea por duelo en duels.log, y otra antes si hay apuesta, para reclamaciones. */
final class DuelLog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path file;
    private final DataThread data;

    DuelLog(Path file, DataThread data) {
        this.file = file;
        this.data = data;
    }

    /** Lo apostado acaba de salir de su inventario. Se apunta ya, por si el servidor se cae antes del final. */
    void staked(Duel d) {
        write(d, "empieza");
    }

    void done(Duel d) {
        write(d, (d.winner < 0 ? "sin ganador" : "gana " + d.sides[d.winner].name) + " (" + d.reason + ")");
    }

    private void write(Duel d, String what) {
        String line = "[" + LocalDateTime.now().format(TIME) + "] #" + d.id + " " + side(d.sides[0]) + " vs "
                + side(d.sides[1]) + " | " + (d.own() ? "inventario propio" : "kit " + d.terms.kit().name())
                + " | " + (d.terms.bet() ? "apuestas: " + stake(d.sides[0]) + ", " + stake(d.sides[1]) : "sin apuesta")
                + " | arena " + d.arena.name() + " | " + what + System.lineSeparator();
        data.run(() -> {
            try {
                Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static String stake(Duel.Side s) {
        return s.name + " " + s.describeStake();
    }

    private static String side(Duel.Side s) {
        return s.name + " (" + s.id + ")";
    }
}
