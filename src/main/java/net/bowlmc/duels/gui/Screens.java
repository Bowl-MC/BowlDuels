package net.bowlmc.duels.gui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.loadout.Kits;
import net.bowlmc.duels.player.Prizes;
import net.bowlmc.kit.menu.ConfirmMenu;
import net.bowlmc.kit.menu.ItemBuilder;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Abre los menus. */
public final class Screens {
    final Messages messages;
    final DuelManager duels;
    final Kits kits;
    final Prizes prizes;
    final Supplier<DuelsConfig> config;

    public Screens(Messages messages, DuelManager duels, Kits kits, Prizes prizes, Supplier<DuelsConfig> config) {
        this.messages = messages;
        this.duels = duels;
        this.kits = kits;
        this.prizes = prizes;
        this.config = config;
    }

    /** /duel jugador: preparar el reto o, si el otro ya le habia retado, contestarle. */
    public void challenge(Player p, String name) {
        Player other = duels.target(p, name);
        if (other == null) {
            return;
        }
        if (duels.request(other.getUniqueId(), p.getUniqueId()).isPresent()) {
            answer(p, other);
        } else if (duels.canDuel(p, other)) {
            new ChallengeMenu(this, p, other).open();
        }
    }

    /** Ensena las condiciones del reto de {@code from} para aceptarlo o no. */
    public void answer(Player p, Player from) {
        Terms t = duels.request(from.getUniqueId(), p.getUniqueId()).orElse(null);
        if (t == null) {
            messages.send(p, "request.none", Map.of("player", from.getName()));
        } else if (duels.canDuel(p, from)) {
            new AnswerMenu(this, p, from, t).open();
        }
    }

    public void prizes(Player p) {
        if (duels.inDuel(p.getUniqueId()) || duels.locked(p.getUniqueId())) {
            messages.send(p, "error.busy", Map.of());
        } else if (prizes.of(p.getUniqueId()).isEmpty()) {
            messages.send(p, "prizes.none", Map.of());
        } else {
            new PrizesMenu(this, p).open();
        }
    }

    /** Confirmar que se apuesta el inventario propio. */
    void confirmOwn(Player p, String rival, Runnable yes, Runnable no) {
        ItemStack summary = new ItemBuilder(messages, Material.CHEST).name("menu.own-risk")
                .lore("menu.own-risk-lore", Map.of("player", rival)).build();
        new ConfirmMenu(messages, p, summary, yes, no).open();
    }

    static void click(Player p) {
        p.playSound(p.getLocation(), "ui.button.click", 0.6f, 1.2f);
    }

    /** Condiciones en la descripcion de un objeto. */
    ItemStack summary(Terms t, String rival) {
        Map<String, String> args = new HashMap<>(duels.args(t, "player", rival));
        return new ItemBuilder(messages, t.own() ? Material.CHEST : t.kit().icon()).name("menu.summary", args)
                .lore(t.own() ? "menu.summary-own" : "menu.summary-kit", args).build();
    }

    List<Integer> grid() {
        return java.util.stream.IntStream.range(0, Kits.MAX).map(i -> 10 + i % 7 + i / 7 * 9).boxed().toList();
    }
}
