package net.bowlmc.duels.gui;

import java.util.Map;
import java.util.function.Supplier;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.loadout.Kits;
import net.bowlmc.duels.loadout.Summary;
import net.bowlmc.duels.player.Prizes;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.DuelStore;
import net.bowlmc.kit.menu.ItemBuilder;
import net.bowlmc.kit.text.Messages;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Abre los menus. */
public final class Screens {
    final Messages messages;
    final DuelManager duels;
    final Kits kits;
    final Prizes prizes;
    final Supplier<DuelsConfig> config;
    private final DataThread data;
    private final DuelStore store;

    public Screens(Messages messages, DuelManager duels, Kits kits, Prizes prizes, Supplier<DuelsConfig> config,
            DataThread data, DuelStore store) {
        this.messages = messages;
        this.duels = duels;
        this.kits = kits;
        this.prizes = prizes;
        this.config = config;
        this.data = data;
        this.store = store;
    }

    private boolean busy(Player p) {
        return duels.inDuel(p.getUniqueId()) || duels.locked(p.getUniqueId());
    }

    /** El menu principal. Devuelve false si esta en un duelo: ahi no pinta nada. */
    public boolean main(Player p) {
        if (busy(p)) {
            return false;
        }
        MainMenu menu = new MainMenu(this, p);
        menu.open();
        data.run(() -> store.score(p.getUniqueId()), menu::score, () -> { });
        return true;
    }

    /** Preparar el reto o, si el otro ya le habia retado, contestarle. Devuelve false si no se puede (y se avisa). */
    public boolean challenge(Player p, String name) {
        Player other = duels.target(p, name);
        if (other == null) {
            return false;
        }
        if (duels.request(other.getUniqueId(), p.getUniqueId()).isPresent()) {
            return answer(p, other);
        }
        if (!duels.canDuel(p, other)) {
            return false;
        }
        new ChallengeMenu(this, p, other).open();
        return true;
    }

    /** Ensena las condiciones del reto de {@code from} para aceptarlo o no. */
    public boolean answer(Player p, Player from) {
        Terms t = duels.request(from.getUniqueId(), p.getUniqueId()).orElse(null);
        if (t == null) {
            messages.send(p, "request.none", Map.of("player", from.getName()));
            return false;
        }
        if (!duels.canDuel(p, from)) {
            return false;
        }
        new AnswerMenu(this, p, from, t).open();
        return true;
    }

    public boolean prizes(Player p) {
        if (busy(p)) {
            messages.send(p, "error.busy", Map.of());
            return false;
        }
        if (prizes.of(p.getUniqueId()).isEmpty()) {
            messages.send(p, "prizes.nothing", Map.of());
            return false;
        }
        new PrizesMenu(this, p).open();
        return true;
    }

    static void click(Player p) {
        p.playSound(p.getLocation(), "ui.button.click", 0.6f, 1.2f);
    }

    /** Las lineas con lo que trae un kit. */
    void contents(ItemBuilder text, ItemStack[] items) {
        Summary.of(items).forEach((what, n) -> text.lore("menu.has-" + what, Map.of("count", String.valueOf(n))));
    }
}
