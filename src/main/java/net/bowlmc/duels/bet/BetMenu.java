package net.bowlmc.duels.bet;

import java.util.List;
import java.util.Map;
import net.bowlmc.duels.domain.Amounts;
import net.bowlmc.duels.domain.Handshake;
import net.bowlmc.duels.domain.Offer;
import net.bowlmc.kit.menu.ItemBuilder;
import net.bowlmc.kit.menu.Wave;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * El cofre doble de la apuesta, partido por una columna de cristales: a la izquierda lo de quien mira y a la derecha
 * lo del rival. Solo ensena copias. Ningun objeto de verdad pasa por aqui.
 */
public final class BetMenu {
    static final int READY = 45;
    static final int COINS = 46;
    static final int CANCEL = 48;
    private static final int SIZE = 54;
    private static final int MY_HEAD = 47;
    private static final int HELP = 50;
    private static final int THEIR_HEAD = 51;
    private static final int THEIR_COINS = 52;
    private static final int THEIR_STATE = 53;
    private static final int COLUMNS = 4;
    private static final int DIVIDER = 4;
    /** Como en los demas menus de duelos: una onda calida que sale del centro. */
    private static final Wave WAVE = new Wave(22, List.of(Material.BROWN_STAINED_GLASS_PANE,
            Material.ORANGE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE,
            Material.ORANGE_STAINED_GLASS_PANE));
    private static final long WAVE_MILLIS = 600;

    /** Identifica la ventana: de que apuesta y de que lado. */
    public record Holder(Table table, int side) implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return table.side(side).menu;
        }
    }

    private final Messages messages;

    BetMenu(Messages messages) {
        this.messages = messages;
    }

    Inventory create(Table table, int side) {
        Table.Side me = table.side(side);
        Table.Side other = table.side(1 - side);
        Map<String, String> who = Map.of("player", other.name);
        Inventory inv = Bukkit.createInventory(new Holder(table, side), SIZE, messages.plain("menu.title.bet", who));
        inv.setItem(MY_HEAD, item(Material.PLAYER_HEAD, "menu.bet-mine", who).head(me.player()).build());
        inv.setItem(THEIR_HEAD, item(Material.PLAYER_HEAD, "menu.bet-theirs", who).head(other.player()).build());
        inv.setItem(CANCEL, icon(Material.BARRIER, "menu.bet-cancel", who));
        inv.setItem(HELP, icon(Material.BOOK, "menu.bet-help", who));
        return inv;
    }

    /** Posicion en la apuesta propia del hueco pulsado, o -1 si no es de esa mitad. */
    static int offerIndex(int slot) {
        return slot >= 0 && slot < READY && slot % 9 < COLUMNS ? slot / 9 * COLUMNS + slot % 9 : -1;
    }

    static int slotOf(int index, boolean mine) {
        return index / COLUMNS * 9 + index % COLUMNS + (mine ? 0 : DIVIDER + 1);
    }

    void paint(Table table, int side, long now, boolean money, int totalSeconds) {
        Table.Side me = table.side(side);
        Table.Side other = table.side(1 - side);
        Inventory inv = me.menu;
        offer(inv, me.offer, true);
        offer(inv, other.offer, false);
        Handshake h = table.handshake;
        inv.setItem(READY, ready(h, side, now));
        inv.setItem(COINS, money
                ? icon(Material.GOLD_INGOT, "menu.bet-coins", Map.of("bet", Amounts.format(me.offer.coins())))
                : icon(Material.GRAY_DYE, "menu.bet-no-coins", Map.of()));
        Map<String, String> who = Map.of("bet", Amounts.format(other.offer.coins()), "player", other.name);
        inv.setItem(THEIR_COINS, icon(Material.GOLD_INGOT, "menu.bet-their-coins", who));
        inv.setItem(THEIR_STATE, other.prompting() ? icon(Material.YELLOW_CONCRETE, "menu.bet-their-typing", who)
                : h.ready(1 - side) ? icon(Material.LIME_CONCRETE, "menu.bet-their-ready", who)
                : icon(Material.RED_CONCRETE, "menu.bet-their-waiting", who));
        divider(inv, h.countdown(now), totalSeconds, now);
    }

    private static void offer(Inventory inv, Offer<ItemStack> offer, boolean mine) {
        List<Offer.Line<ItemStack>> lines = offer.lines();
        for (int i = 0; i < Offer.MAX_LINES; i++) {
            inv.setItem(slotOf(i, mine), i < lines.size() ? lines.get(i).item().asQuantity(lines.get(i).amount())
                    : null);
        }
    }

    private ItemStack ready(Handshake h, int side, long now) {
        if (h.ready(side)) {
            return icon(Material.LIME_CONCRETE, "menu.bet-ready", Map.of());
        }
        int wait = h.lockedSeconds(now);
        if (wait > 0) {
            return icon(Material.YELLOW_CONCRETE, "menu.bet-locked", Map.of("seconds", String.valueOf(wait)))
                    .asQuantity(wait);
        }
        return icon(Material.RED_CONCRETE, "menu.bet-accept", Map.of());
    }

    private static int frame(long now) {
        return (int) (now / WAVE_MILLIS % WAVE.colors().size());
    }

    /** Mueve la onda de la columna del centro. Durante la cuenta atras no hay onda. */
    void wave(Table table, long now) {
        int frame = frame(now);
        if (frame != table.wave && table.handshake.countdown(now) < 0) {
            table.wave = frame;
            table.sides.forEach(s -> divider(s.menu, -1, 0, now));
        }
    }

    /** La columna del centro se va poniendo verde durante la cuenta atras. */
    private void divider(Inventory inv, int left, int total, long now) {
        int frame = frame(now);
        int green = left < 0 ? 0 : (int) Math.ceil(6.0 * (total - left + 1) / (total + 1));
        for (int row = 0; row < 6; row++) {
            ItemStack pane = left < 0 ? new ItemBuilder(messages, WAVE.at(row * 9 + DIVIDER, frame)).build()
                    : new ItemBuilder(messages, row < green ? Material.LIME_STAINED_GLASS_PANE
                            : Material.WHITE_STAINED_GLASS_PANE)
                            .name("menu.bet-countdown", Map.of("seconds", String.valueOf(left))).build()
                            .asQuantity(Math.max(1, left));
            inv.setItem(row * 9 + DIVIDER, pane);
        }
    }

    private ItemBuilder item(Material material, String key, Map<String, String> args) {
        ItemBuilder b = new ItemBuilder(messages, material).name(key, args);
        return messages.has(key + "-lore") ? b.lore(key + "-lore", args) : b;
    }

    private ItemStack icon(Material material, String key, Map<String, String> args) {
        return item(material, key, args).build();
    }
}
