package net.bowlmc.duels.duel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.duels.domain.Movement.State;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.DuelStore;
import net.bowlmc.kit.hook.Money;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * Mueve coins apuntando antes cada movimiento con el saldo que habia, para saber tras una caida si llego a hacerse.
 */
public final class Escrow {
    /** Lo que se le da a la economia para guardar el saldo en su archivo antes de darlo por hecho. */
    private static final long SAVED_TICKS = 20L;
    private static final int MAX_TRIES = 20;

    private final Plugin plugin;
    private final Logger logger;
    private final DataThread data;
    private final DuelStore store;
    private final Money money;
    /** Pagos que la economia ha rechazado: se vuelven a intentar. */
    private final List<Movement> failed = new ArrayList<>();
    /** Hechos hace menos de un segundo, sin apuntar aun. */
    private final List<Movement> settling = new ArrayList<>();

    public Escrow(Plugin plugin, DataThread data, DuelStore store, Money money) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.data = data;
        this.store = store;
        this.money = money;
    }

    public boolean available() {
        return money.available();
    }

    public long balance(UUID player) {
        return money.balance(offline(player));
    }

    private static OfflinePlayer offline(UUID player) {
        OfflinePlayer online = Bukkit.getPlayer(player);
        return online != null ? online : Bukkit.getOfflinePlayer(player);
    }

    /** Hace los movimientos y devuelve los que han salido bien. */
    public void run(List<Movement> movements, Consumer<List<Movement>> then) {
        run(movements, then, 0);
    }

    private void run(List<Movement> movements, Consumer<List<Movement>> then, int tries) {
        if (movements.isEmpty()) {
            then.accept(List.of());
            return;
        }
        List<Movement> trying = movements.stream().map(m -> m.trying(balance(m.player()))).toList();
        data.run(() -> {
            store.save(trying);
            return null;
        }, saved -> {
            // El saldo apuntado tiene que ser el de justo antes. Si ha cambiado mientras se escribia, otra vez.
            if (tries < MAX_TRIES && trying.stream().anyMatch(m -> balance(m.player()) != m.before())) {
                run(movements, then, tries + 1);
                return;
            }
            perform(trying, then);
        }, () -> {
            movements.stream().filter(m -> !m.takes()).forEach(failed::add);
            then.accept(List.of());
        });
    }

    private void perform(List<Movement> trying, Consumer<List<Movement>> then) {
        List<Movement> done = new ArrayList<>();
        List<Movement> bad = new ArrayList<>();
        for (Movement m : trying) {
            boolean ok = m.takes() ? money.take(offline(m.player()), -m.amount())
                    : money.give(offline(m.player()), m.amount());
            if (ok) {
                done.add(m.with(State.DONE));
            } else if (m.takes()) {
                bad.add(m.with(State.VOID));
            } else {
                Movement again = m.with(State.QUEUED);
                bad.add(again);
                failed.add(again);
                logger.warning("No se han podido pagar " + m.amount() + " a " + m.name() + " (" + m.player()
                        + ") del duelo " + m.duel() + ". Se volvera a intentar.");
            }
        }
        if (!bad.isEmpty()) {
            data.run(() -> store.save(bad));
        }
        settling.addAll(done);
        if (data.isClosing()) {
            settle(done);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> settle(done), SAVED_TICKS);
        }
        then.accept(done);
    }

    private void settle(Collection<Movement> done) {
        if (settling.removeAll(done)) {
            data.run(() -> store.save(done));
        }
    }

    /** Cada pocos minutos: lo que no se pudo pagar. */
    public void retry() {
        if (!failed.isEmpty() && available()) {
            List<Movement> again = List.copyOf(failed);
            failed.clear();
            run(again, done -> { });
        }
    }

    /** Al apagar: lo ya hecho consta como hecho. */
    public void close() {
        settle(List.copyOf(settling));
    }
}
