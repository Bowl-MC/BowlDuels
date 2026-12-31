package net.bowlmc.duels.gui;

import java.util.Map;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.player.Items;
import net.bowlmc.kit.menu.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Las condiciones de un reto recibido: aceptar o no. */
final class AnswerMenu extends WarmMenu {
    private static final int VERSUS = 4;
    private static final int YES = 20;
    private static final int SUMMARY = 22;
    private static final int NO = 24;
    private static final int LOOK = 40;

    private final Player from;
    private final Terms terms;

    AnswerMenu(Screens screens, Player p, Player from, Terms terms) {
        super(screens, p, screens.messages.plain("menu.title.answer", Map.of("player", from.getName())), 5, SUMMARY);
        this.from = from;
        this.terms = terms;
    }

    @Override
    protected void render() {
        Map<String, String> args = screens.duels.args(terms, "player", from.getName());
        versus(VERSUS, from.getName(), from);
        button(YES, item(Material.LIME_CONCRETE).name("menu.accept")
                .lore(terms.bet() ? "menu.accept-bet-lore" : "menu.accept-lore").build(), t -> {
            viewer.closeInventory();
            screens.duels.confirm(viewer, from, terms);
        });
        button(NO, item(Material.RED_CONCRETE).name("menu.reject").lore("menu.reject-lore").build(), t -> {
            viewer.closeInventory();
            screens.duels.deny(viewer, from);
        });
        if (terms.own()) {
            set(SUMMARY, item(Material.CHEST).name("menu.mine").lore("menu.answer-own", args).build());
            button(LOOK, item(Material.ENDER_EYE).name("menu.look-rival", Map.of("player", from.getName(), "count",
                    String.valueOf(Items.present(terms.shown()).size()))).lore("menu.look-lore").build(), t -> {
                Screens.click(viewer);
                PreviewMenu.player(screens, viewer, from.getName(), terms.shown(), this).open();
            });
            return;
        }
        ItemBuilder text = item(Material.STONE).name("menu.kit-name", args);
        screens.contents(text, terms.kit().items());
        set(SUMMARY, dress(terms.kit().icon(), text.lore("menu.answer-kit", args)));
        button(LOOK, item(Material.ENDER_EYE).name("menu.look-kit", args).lore("menu.look-lore").build(), t -> {
            Screens.click(viewer);
            PreviewMenu.kit(screens, viewer, terms.kit(), this).open();
        });
    }
}
