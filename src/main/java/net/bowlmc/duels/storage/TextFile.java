package net.bowlmc.duels.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Los archivos que escribe el plugin (kits.yml y arenas.yml). */
public final class TextFile {
    private TextFile() {
    }

    /**
     * Lee el archivo, o uno vacio si no existe. Uno que no se entiende es un error: seguir como si estuviera vacio
     * acabaria escribiendo encima.
     */
    public static YamlConfiguration read(Path file) {
        YamlConfiguration y = new YamlConfiguration();
        if (Files.exists(file)) {
            try {
                y.loadFromString(Files.readString(file));
            } catch (IOException | InvalidConfigurationException e) {
                throw new IllegalStateException("No se pudo leer " + file + ": " + e.getMessage(), e);
            }
        }
        return y;
    }

    /** Escribe aparte y cambia de golpe: un corte a mitad no deja el archivo a medias. */
    public static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, text);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
