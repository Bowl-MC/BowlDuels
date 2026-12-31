package net.bowlmc.duels.gui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.bowlmc.duels.domain.Slots;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.loadout.Kit;
import net.bowlmc.duels.loadout.Kits;
import net.bowlmc.kit.menu.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Preparar un reto en tres pasos: con que se juega, si hay apuesta y retar. */
final class ChallengeMenu extends WarmMenu {
    private static final int BACK = 0;
    private static final int VERSUS = 4;
    private static final int KITS_ROW = 1;
    private static final int KITS_ROWS = 3;
    private static final int STEP_ONE = 18;
    private static final int LOOK = 26;
    private static final int STEP_TWO = 36;
    private static final int NO_BET = 39;
    private static final int BET = 41;
    private static final int STEP_THREE = 45;
    private static final int SEND = 49;
    /** Kits y, al final, el inventario propio. */
    private static final int OPTIONS = Kits.MAX + 1;

    private final UUID rival;
    private final String rivalName;
    private final Set<Integer> around = new HashSet<>();
    private String kit;
    private boolean own;
    private boolean bet;

    ChallengeMenu(Screens screens, Player p, Player rival) {
        super(screens, p, screens.messages.plain("menu.title.challenge", Map.of("player", rival.getName())), 6, VERSUS);
        this.rival = rival.getUniqueId();
        this.rivalName = rival.getName();
    }

    /** Lo elegido va rodeado de verde: el brillo no se ve en todos los objetos. */
    @Override
    protected Material backgroundAt(int slot, int frame) {
        return around.contains(slot) ? Material.LIME_STAINED_GLASS_PANE : super.backgroundAt(slot, frame);
    }

    @Override
    protected void render() {
        around.clear();
        Kit chosen = own ? null : screens.kits.get(kit);
        boolean ready = own || chosen != null;
        back(BACK, () -> screens.main(viewer));
        versus(VERSUS, rivalName, Bukkit.getOfflinePlayer(rival));
        step(STEP_ONE, 1, ready);
        options(chosen);
        if (chosen != null) {
            Map<String, String> args = Map.of("kit", chosen.id());
            button(LOOK, item(Material.ENDER_EYE).name("menu.look-kit", args).lore("menu.look-lore").build(),
                    t -> look(chosen));
        }
        if (screens.duels.betsOpen()) {
            step(STEP_TWO, 2, true);
            choice(NO_BET, Material.WOODEN_SWORD, "menu.fun", !bet, () -> bet = false);
            choice(BET, Material.GOLD_INGOT, "menu.stake", bet, () -> bet = true);
        }
        step(STEP_THREE, screens.duels.betsOpen() ? 3 : 2, false);
        button(SEND, item(ready ? Material.LIME_CONCRETE : Material.LIGHT_GRAY_CONCRETE)
                .name(ready ? "menu.go" : "menu.go-wait").lore(ready ? "menu.go-lore" : "menu.go-wait-lore",
                        Map.of("player", rivalName)).build(), t -> {
            if (ready) {
                send();
            } else {
                viewer.playSound(viewer.getLocation(), "block.note_block.bass", 0.6f, 0.8f);
            }
        });
    }

    private void step(int slot, int number, boolean done) {
        String key = slot == STEP_ONE ? "menu.step-kit" : slot == STEP_TWO ? "menu.step-bet" : "menu.step-go";
        set(slot, item(done ? Material.LIME_DYE : Material.ORANGE_DYE)
                .name(key, Map.of("step", String.valueOf(number))).build().asQuantity(number));
    }

    private void options(Kit chosen) {
        List<Kit> kits = screens.kits.all();
        boolean ownOpen = screens.config.get().ownInventory();
        int shown = Math.min(kits.size(), OPTIONS - (ownOpen ? 1 : 0));
        List<Integer> slots = new ArrayList<>(Slots.centered(shown + (ownOpen ? 1 : 0), KITS_ROW, KITS_ROWS));
        for (int i = 0; i < shown; i++) {
            Kit k = kits.get(i);
            boolean is = k.equals(chosen);
            ItemBuilder text = item(Material.STONE).name("menu.kit-name", Map.of("kit", k.id())).glow(is);
            if (is) {
                text.lore("menu.chosen");
            }
            screens.contents(text, k.items());
            button(slots.get(i), dress(k.icon(), text.lore(is ? "menu.kit-chosen-lore" : "menu.kit-pick-lore")), t -> {
                if (t.isRightClick()) {
                    look(k);
                } else {
                    kit = k.id();
                    own = false;
                    changed();
                }
            });
            ring(slots.get(i), is);
        }
        if (ownOpen) {
            choice(slots.getLast(), Material.CHEST, "menu.mine", own, () -> own = true);
        }
        if (slots.isEmpty()) {
            set(22, item(Material.BARRIER).name("menu.no-kits").build());
        }
    }

    /** Un boton que se elige: verde alrededor, brillo y una linea que lo dice. */
    private void choice(int slot, Material m, String key, boolean is, Runnable pick) {
        ItemBuilder b = item(Material.STONE).name(key).glow(is);
        if (is) {
            b.lore("menu.chosen");
        }
        button(slot, dress(new ItemStack(m), b.lore(key + "-lore")), t -> {
            pick.run();
            changed();
        });
        ring(slot, is);
    }

    /** Rodea de verde lo elegido, sin salirse de las filas de su paso. */
    private void ring(int slot, boolean is) {
        if (!is) {
            return;
        }
        boolean kits = slot / 9 < KITS_ROW + KITS_ROWS;
        for (int row = slot / 9 - 1; row <= slot / 9 + 1; row++) {
            if (kits ? row >= KITS_ROW && row < KITS_ROW + KITS_ROWS : row == slot / 9) {
                int middle = row * 9 + slot % 9;
                around.addAll(List.of(middle - 1, middle, middle + 1));
            }
        }
    }

    private void look(Kit k) {
        Screens.click(viewer);
        PreviewMenu.kit(screens, viewer, k, this).open();
    }

    private void changed() {
        viewer.playSound(viewer.getLocation(), "block.note_block.pling", 0.6f, 1.4f);
        refresh();
    }

    private void send() {
        Player other = other();
        Kit k = own ? null : screens.kits.get(kit);
        if (other == null) {
            return;
        }
        if (own) {
            new OwnMenu(screens, viewer, rivalName, () -> {
                Player still = other();
                if (still != null) {
                    viewer.closeInventory();
                    screens.duels.send(viewer, still, DuelManager.ownTerms(viewer, bet));
                }
            }, this::open).open();
        } else if (k == null) {
            // Lo acaban de borrar.
            refresh();
        } else {
            viewer.closeInventory();
            screens.duels.send(viewer, other, new Terms(k, bet, null, null));
        }
    }

    /** El rival, si todavia se puede. Si no, se le dice y vuelve al menu principal. */
    private Player other() {
        Player other = screens.duels.target(viewer, rivalName);
        if (other != null && screens.duels.canDuel(viewer, other)) {
            return other;
        }
        screens.main(viewer);
        return null;
    }
}
