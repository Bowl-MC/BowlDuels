package net.bowlmc.duels.gui;

import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Confirmar que se juega el inventario propio. */
final class OwnMenu extends WarmMenu {
    private static final int YES = 11;
    private static final int RISK = 13;
    private static final int NO = 15;

    private final String rival;
    private final Runnable onYes;
    private final Runnable onNo;

    OwnMenu(Screens screens, Player p, String rival, Runnable onYes, Runnable onNo) {
        super(screens, p, screens.messages.plain("menu.title.confirm", Map.of()), 3, RISK);
        this.rival = rival;
        this.onYes = onYes;
        this.onNo = onNo;
    }

    @Override
    protected void render() {
        button(YES, item(Material.LIME_CONCRETE).name("menu.confirm.yes").lore("menu.confirm.yes-lore").build(),
                t -> onYes.run());
        set(RISK, item(Material.CHEST).name("menu.own-risk").lore("menu.own-risk-lore", Map.of("player", rival))
                .build());
        button(NO, item(Material.RED_CONCRETE).name("menu.confirm.no").lore("menu.confirm.no-lore").build(),
                t -> onNo.run());
    }
}
