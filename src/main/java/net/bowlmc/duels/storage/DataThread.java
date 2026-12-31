package net.bowlmc.duels.storage;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.bowlmc.kit.data.WriteQueue;
import org.bukkit.plugin.Plugin;

/**
 * El unico hilo del plugin. El trabajo va en el y la respuesta vuelve al hilo principal. Al apagar no hay mas ticks:
 * desde {@link #closing()} se espera a que acabe y la respuesta se da ahi mismo.
 */
public final class DataThread implements AutoCloseable {
    private static final Duration CLOSING_WAIT = Duration.ofSeconds(5);

    private final Plugin plugin;
    private final WriteQueue queue;
    private boolean closing;

    public DataThread(Plugin plugin) {
        this.plugin = plugin;
        this.queue = new WriteQueue(plugin.getName(), plugin.getLogger());
    }

    public void run(Runnable work) {
        queue.submit(work);
    }

    /** {@code failed} se llama en vez de {@code then} si el trabajo falla (y ya se ha registrado el error). */
    public <T> void run(Supplier<T> work, Consumer<T> then, Runnable failed) {
        AtomicReference<Runnable> answer = new AtomicReference<>(failed);
        Runnable job = () -> {
            try {
                T result = work.get();
                answer.set(() -> then.accept(result));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Fallo al guardar los datos de los duelos", e);
            }
        };
        if (closing) {
            queue.submit(job);
            try {
                queue.flush(CLOSING_WAIT);
            } catch (IllegalStateException e) {
                plugin.getLogger().severe("Los datos tardan demasiado en guardarse: " + e.getMessage());
            }
            answer.get().run();
            return;
        }
        queue.submit(() -> {
            job.run();
            // Si el plugin se apaga entre medias no hay respuesta: al arrancar se retoma desde lo guardado.
            if (plugin.isEnabled()) {
                plugin.getServer().getScheduler().runTask(plugin, () -> answer.get().run());
            }
        });
    }

    public void closing() {
        closing = true;
    }

    public boolean isClosing() {
        return closing;
    }

    @Override
    public void close() {
        queue.close();
    }
}
