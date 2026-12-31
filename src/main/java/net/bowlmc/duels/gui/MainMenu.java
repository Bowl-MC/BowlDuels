package net.bowlmc.duels.gui;

import java.util.List;
import java.util.Map;
import net.bowlmc.duels.domain.Slots;
import net.bowlmc.duels.duel.Terms;
import net.bowlmc.duels.storage.Score;
import net.bowlmc.kit.menu.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** /duel a secas: a quien retar, quien te reta y tus premios. */
final class MainMenu extends WarmMenu {
    private static final int ME = 4;
    private static final int RIVALS_ROW = 1;
    private static final int RIVALS_ROWS = 3;
    private static final int PER_PAGE = RIVALS_ROWS * Slots.COLUMNS;
    private static final int REQUESTS_ROW = 4;
    private static final int NOBODY = 22;
    private static final int BEFORE = 45;
    private static final int HELP = 47;
    private static final int PRIZES = 49;
    private static final int CLOSE = 51;
    private static final int AFTER = 53;

    private int page;
    private boolean challenged;
    private Score score;

    MainMenu(Screens screens, Player p) {
        super(screens, p, screens.messages.plain("menu.title.main", Map.of()), 6, NOBODY);
    }

    /** Llega un poco despues de abrir: se lee de la base sin parar el servidor. */
    void score(Score s) {
        this.score = s;
        if (getInventory().getViewers().contains(viewer)) {
            refresh();
        }
    }

    @Override
    protected Material backgroundAt(int slot, int frame) {
        // La fila de los retos recibidos se distingue de lejos.
        return challenged && slot / 9 == REQUESTS_ROW ? Material.LIME_STAINED_GLASS_PANE
                : super.backgroundAt(slot, frame);
    }

    @Override
    protected void render() {
        ItemBuilder me = head(viewer).name("menu.hello", Map.of("player", viewer.getName()));
        if (score != null) {
            me.lore(score.won() + score.lost() == 0 ? "menu.score-none" : "menu.score",
                    Map.of("won", String.valueOf(score.won()), "lost", String.valueOf(score.lost())));
        }
        set(ME, me.build());
        List<Player> asking = screens.duels.challengers(viewer);
        rivals(asking);
        requests(asking);
        set(HELP, item(Material.BOOK).name("menu.how").lore("menu.how-lore").build());
        int prizes = screens.prizes.of(viewer.getUniqueId()).size();
        button(PRIZES, item(prizes > 0 ? Material.CHEST : Material.CHEST_MINECART)
                .name(prizes > 0 ? "menu.prizes" : "menu.prizes-none", Map.of("count", String.valueOf(prizes)))
                .lore(prizes > 0 ? "menu.prizes-lore" : "menu.prizes-none-lore").glow(prizes > 0).build(), t -> {
            Screens.click(viewer);
            if (!screens.prizes(viewer)) {
                refresh();
            }
        });
        button(CLOSE, item(Material.BARRIER).name("menu.close").build(), t -> viewer.closeInventory());
    }

    private void rivals(List<Player> asking) {
        List<Player> all = screens.duels.rivals(viewer);
        if (all.isEmpty()) {
            set(NOBODY, item(Material.CAMPFIRE).name("menu.nobody").lore("menu.nobody-lore").build());
            return;
        }
        int pages = Slots.pages(all.size(), PER_PAGE);
        page = Math.min(page, pages - 1);
        List<Player> shown = Slots.page(all, page, PER_PAGE);
        List<Integer> slots = Slots.centered(shown.size(), RIVALS_ROW, RIVALS_ROWS);
        for (int i = 0; i < shown.size(); i++) {
            Player other = shown.get(i);
            boolean asks = asking.contains(other);
            button(slots.get(i), head(other).name("menu.player", Map.of("player", other.getName()))
                    .lore(asks ? "menu.player-asks-lore" : "menu.player-lore").build(), t -> go(other.getName()));
        }
        pages(page, pages, BEFORE, AFTER, p -> {
            page = p;
            refresh();
        });
    }

    private void requests(List<Player> asking) {
        challenged = !asking.isEmpty();
        List<Integer> slots = Slots.centered(asking.size(), REQUESTS_ROW, 1);
        for (int i = 0; i < slots.size(); i++) {
            Player from = asking.get(i);
            Terms t = screens.duels.request(from.getUniqueId(), viewer.getUniqueId()).orElse(null);
            if (t != null) {
                Map<String, String> args = screens.duels.args(t, "player", from.getName());
                button(slots.get(i), head(from).name("menu.asks", args).lore("menu.asks-lore", args).build(),
                        x -> go(from.getName()));
            }
        }
    }

    /** Preparar el reto o, si el otro ya le habia retado, contestarle. Si no se puede, se le dice y se pone al dia. */
    private void go(String name) {
        Screens.click(viewer);
        if (!screens.challenge(viewer, name)) {
            refresh();
        }
    }
}
