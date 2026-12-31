package net.bowlmc.duels.gui;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.domain.Amounts;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.loadout.Kit;
import net.bowlmc.kit.menu.Menu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Con que kit y cuanto se apuesta. */
final class ChallengeMenu extends Menu {
    private static final int RIVAL = 4;
    private static final int OWN = 46;
    private static final int BET = 49;
    private static final int SEND = 52;

    private final Screens screens;
    private final UUID rival;
    private final String rivalName;
    private Kit kit;
    private boolean own;
    private long bet;

    ChallengeMenu(Screens screens, Player p, Player rival) {
        super(screens.messages, p, screens.messages.plain("menu.title.challenge",
                Map.of("player", rival.getName())), 6);
        this.screens = screens;
        this.rival = rival.getUniqueId();
        this.rivalName = rival.getName();
    }

    void bet(long amount) {
        this.bet = amount;
    }

    @Override
    protected void render() {
        Player other = Bukkit.getPlayer(rival);
        set(RIVAL, item(Material.PLAYER_HEAD).head(other).name("menu.rival", Map.of("player", rivalName)).build());
        List<Kit> kits = screens.kits.all();
        List<Integer> slots = screens.grid();
        for (int i = 0; i < Math.min(kits.size(), slots.size()); i++) {
            Kit k = kits.get(i);
            boolean chosen = !own && kit != null && kit.name().equals(k.name());
            button(slots.get(i), item(k.icon()).name(chosen ? "menu.kit-chosen" : "menu.kit",
                    Map.of("kit", k.name())).lore("menu.kit-lore").glow(chosen).build(), t -> {
                if (t.isRightClick()) {
                    new PreviewMenu(screens, viewer, k.name(), k.items(), this).open();
                    return;
                }
                kit = k;
                own = false;
                changed();
            });
        }
        if (kits.isEmpty()) {
            set(slots.get(10), item(Material.BARRIER).name("menu.no-kits").lore("menu.no-kits-lore").build());
        }
        if (screens.config.get().ownInventory()) {
            button(OWN, item(Material.CHEST).name(own ? "menu.own-chosen" : "menu.own").lore("menu.own-lore")
                    .glow(own).build(), t -> {
                own = true;
                changed();
            });
        }
        if (screens.duels.betsOpen()) {
            Map<String, String> args = Map.of("bet", bet == 0 ? messages.text("word.no-bet")
                    : Amounts.format(bet) + " " + messages.text("word.coins"));
            button(BET, item(Material.GOLD_INGOT).name("menu.bet", args).lore("menu.bet-lore", args).glow(bet > 0)
                    .build(), t -> {
                if (t.isRightClick()) {
                    bet = 0;
                    changed();
                } else {
                    screens.ask(viewer, this);
                }
            });
        }
        boolean ready = own || kit != null;
        ItemStack send = item(ready ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE)
                .name(ready ? "menu.send" : "menu.send-wait").lore(ready ? "menu.send-lore" : "menu.send-wait-lore",
                        Map.of("player", rivalName)).build();
        button(SEND, send, t -> {
            if (ready) {
                send();
            }
        });
    }

    private void changed() {
        Screens.click(viewer);
        refresh();
    }

    private void send() {
        Player other = screens.duels.target(viewer, rivalName);
        if (other == null) {
            viewer.closeInventory();
            return;
        }
        if (!own) {
            viewer.closeInventory();
            screens.duels.send(viewer, other, new Terms(kit, bet, null, null));
            return;
        }
        screens.confirmOwn(viewer, rivalName, () -> {
            viewer.closeInventory();
            Player still = screens.duels.target(viewer, rivalName);
            if (still != null) {
                screens.duels.send(viewer, still, DuelManager.ownTerms(viewer, bet));
            }
        }, this::open);
    }
}
