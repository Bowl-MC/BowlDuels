package net.bowlmc.duels.gui;

import java.util.Map;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.player.Items;
import net.bowlmc.kit.menu.Menu;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Las condiciones de un reto recibido: aceptar o no. */
final class AnswerMenu extends Menu {
    private final Screens screens;
    private final Player from;
    private final Terms terms;

    AnswerMenu(Screens screens, Player p, Player from, Terms terms) {
        super(screens.messages, p, screens.messages.plain("menu.title.answer", Map.of("player", from.getName())), 3);
        this.screens = screens;
        this.from = from;
        this.terms = terms;
    }

    @Override
    protected void render() {
        button(11, item(Material.LIME_CONCRETE).name("menu.accept")
                .lore(terms.bet() ? "menu.accept-bet-lore" : "menu.accept-lore").build(), t -> {
            viewer.closeInventory();
            screens.duels.confirm(viewer, from, terms);
        });
        set(13, screens.summary(terms, from.getName()));
        button(15, item(Material.RED_CONCRETE).name("menu.reject").lore("menu.reject-lore").build(), t -> {
            viewer.closeInventory();
            screens.duels.deny(viewer, from);
        });
        if (terms.own()) {
            button(22, item(Material.ENDER_EYE).name("menu.look-rival", Map.of("player", from.getName(), "count",
                    String.valueOf(Items.present(terms.shown()).size()))).lore("menu.look-lore").build(),
                    t -> new PreviewMenu(screens, viewer, from.getName(), terms.shown(), this).open());
        } else {
            button(22, item(Material.ENDER_EYE).name("menu.look-kit", Map.of("kit", terms.kit().name()))
                    .lore("menu.look-lore").build(),
                    t -> new PreviewMenu(screens, viewer, terms.kit().name(), terms.kit().items(), this).open());
        }
    }
}
