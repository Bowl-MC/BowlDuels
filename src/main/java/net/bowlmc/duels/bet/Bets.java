package net.bowlmc.duels.bet;

import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.domain.Amounts;
import net.bowlmc.duels.domain.Handshake;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * El menu en el que los dos deciden que apuestan. Mientras tanto no se mueve nada: los objetos y las coins siguen
 * siendo de cada uno, y retirarlos es cosa del duelo. Todo en el hilo principal, menos {@link #typed}.
 */
public final class Bets {
    private static final long PROMPT_MILLIS = 30_000;

    /** Lo que el menu necesita saber y pedir al duelo. */
    public interface Host {
        /** Por que ese jugador ya no puede pelear (final de la clave del texto), o null si puede. */
        String problem(Player p);

        boolean moneyAvailable();

        long balance(Player p);

        /**
         * Los dos han aceptado y se ha acabado la cuenta atras. Devuelve false si no hay arena libre: entonces no se
         * ha movido nada y siguen con el menu abierto.
         */
        boolean start(Table table);

        /** Se deja sin apostar. {@code why}: "by" si lo ha dejado {@code who}, o lo que diga {@link #problem}. */
        void leave(Table table, String why, String who);
    }

    private final Plugin plugin;
    private final Messages messages;
    private final Supplier<DuelsConfig> config;
    private final BetMenu menu;
    private final Host host;
    /** Quien tiene que escribir las coins: su siguiente mensaje no sale en el chat. Se mira desde el hilo del chat. */
    private final Map<UUID, Table> prompts = new ConcurrentHashMap<>();

    public Bets(Plugin plugin, Messages messages, Supplier<DuelsConfig> config, Host host) {
        this.plugin = plugin;
        this.messages = messages;
        this.config = config;
        this.menu = new BetMenu(messages);
        this.host = host;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    public Table create(Player a, Player b) {
        DuelsConfig c = config.get();
        return new Table(a, b, new Handshake(c.betLockMillis(), c.betCountdownSeconds() * 1000L));
    }

    /** Abre las dos ventanas. */
    public void open(Table t) {
        for (int i = 0; i < 2; i++) {
            t.side(i).menu = menu.create(t, i);
        }
        paint(t);
        for (Table.Side s : t.sides) {
            show(t, s.player());
        }
        sound(t, "block.ender_chest.open", 1.3f);
    }

    private void show(Table t, Player p) {
        if (!t.closed && p.openInventory(t.side(t.sideOf(p.getUniqueId())).menu) == null) {
            host.leave(t, "by", p.getName());
        }
    }

    private void paint(Table t) {
        long now = now();
        for (int i = 0; i < 2; i++) {
            menu.paint(t, i, now, host.moneyAvailable(), config.get().betCountdownSeconds());
        }
        t.painted = clock(t, now);
    }

    private static int clock(Table t, long now) {
        return t.handshake.lockedSeconds(now) * 1000 + t.handshake.countdown(now) + 1;
    }

    /** Clic en la ventana. El evento ya esta cancelado: aqui solo se cambia la apuesta. {@code own}: su inventario. */
    public void click(Player p, Table t, int side, boolean own, int slot, ClickType type) {
        if (t.closed || !t.side(side).id.equals(p.getUniqueId())) {
            return;
        }
        boolean one = type == ClickType.RIGHT;
        if (!one && type != ClickType.LEFT && type != ClickType.SHIFT_LEFT) {
            return;
        }
        Table.Side me = t.side(side);
        if (own) {
            ItemStack item = slot >= 0 && slot < 36 ? p.getInventory().getItem(slot) : null;
            if (item == null || item.isEmpty()) {
                return;
            }
            boolean changed = one ? me.offer.addOne(slot, item.clone(), item.getAmount())
                    : me.offer.toggle(slot, item.clone(), item.getAmount());
            if (changed) {
                changed(t);
            } else {
                refuse(p);
            }
            return;
        }
        if (me.offer.removeAt(BetMenu.offerIndex(slot))) {
            changed(t);
        } else if (slot == BetMenu.READY) {
            press(p, t, side);
        } else if (slot == BetMenu.CANCEL) {
            host.leave(t, "by", me.name);
        } else if (slot == BetMenu.COINS && host.moneyAvailable()) {
            prompt(p, t, me);
        }
    }

    private void changed(Table t) {
        t.handshake.changed(now());
        paint(t);
        sound(t, "ui.button.click", 1.4f);
    }

    private void press(Player p, Table t, int side) {
        if (t.side(0).offer.isEmpty() && t.side(1).offer.isEmpty()) {
            messages.send(p, "bet.empty", Map.of());
            refuse(p);
            return;
        }
        if (t.side(1 - side).prompting() || t.handshake.press(side, now()) == Handshake.Result.LOCKED) {
            refuse(p);
            return;
        }
        paint(t);
        sound(t, "block.note_block.pling", t.handshake.ready(side) ? 1.6f : 0.8f);
    }

    private static void refuse(Player p) {
        p.playSound(p.getLocation(), "block.note_block.bass", 0.8f, 0.7f);
    }

    private static void sound(Table t, String sound, float pitch) {
        for (Table.Side s : t.sides) {
            Player p = s.player();
            if (p != null) {
                p.playSound(p.getLocation(), sound, 0.7f, pitch);
            }
        }
    }

    // coins por el chat

    private void prompt(Player p, Table t, Table.Side me) {
        me.promptUntil = now() + PROMPT_MILLIS;
        prompts.put(me.id, t);
        t.handshake.reset();
        p.closeInventory();
        messages.send(p, "bet.ask", Map.of("balance", Amounts.format(host.balance(p)),
                "seconds", String.valueOf(PROMPT_MILLIS / 1000)));
        paint(t);
    }

    /** Desde cualquier hilo: si ese mensaje es la respuesta, se recoge y no sale en el chat. */
    public boolean typed(Player p, String text) {
        Table t = prompts.remove(p.getUniqueId());
        if (t == null) {
            return false;
        }
        Bukkit.getScheduler().runTask(plugin, () -> answer(p, t, text));
        return true;
    }

    private void answer(Player p, Table t, String text) {
        Table.Side me = t.side(t.sideOf(p.getUniqueId()));
        if (t.closed || !me.prompting()) {
            return;
        }
        me.promptUntil = 0;
        if (!text.trim().equalsIgnoreCase(messages.text("word.cancel"))) {
            OptionalLong amount = Amounts.parse(text);
            if (amount.isEmpty()) {
                messages.send(p, "bet.bad", Map.of());
            } else {
                String error = refused(p, amount.getAsLong());
                if (error != null) {
                    DuelsConfig c = config.get();
                    messages.send(p, error, Map.of("min", Amounts.format(c.minBet()), "max",
                            Amounts.format(c.maxBet()), "bet", Amounts.format(amount.getAsLong()), "balance",
                            Amounts.format(host.balance(p))));
                } else if (me.offer.setCoins(amount.getAsLong())) {
                    t.handshake.changed(now());
                }
            }
        }
        paint(t);
        show(t, p);
    }

    /** Por que no puede apostar esas coins (clave del texto), o null si puede. */
    private String refused(Player p, long coins) {
        DuelsConfig c = config.get();
        if (coins == 0) {
            return null;
        }
        return !host.moneyAvailable() ? "bet.closed" : coins < c.minBet() ? "bet.min"
                : coins > c.maxBet() ? "bet.max" : coins > host.balance(p) ? "bet.not-enough" : null;
    }

    // paso del tiempo

    public void step(Table t) {
        long now = now();
        for (Table.Side s : t.sides) {
            Player p = s.player();
            String why = p == null ? "by" : host.problem(p);
            if (why != null) {
                host.leave(t, why, s.name);
                return;
            }
            if (s.prompting() && now > s.promptUntil && prompts.remove(s.id) != null) {
                s.promptUntil = 0;
                messages.send(p, "bet.timeout", Map.of());
                paint(t);
                show(t, p);
                if (t.closed) {
                    return;
                }
            }
        }
        if (prune(t)) {
            changed(t);
        } else if (t.handshake.due(now)) {
            finish(t);
        } else if (clock(t, now) != t.painted) {
            int left = t.handshake.countdown(now);
            paint(t);
            if (left > 0) {
                sound(t, "block.note_block.hat", 1.2f);
            }
        } else {
            menu.wave(t, now);
        }
    }

    private static boolean prune(Table t) {
        boolean changed = false;
        for (Table.Side s : t.sides) {
            changed |= s.offer.prune(s.player().getInventory()::getItem, ItemStack::isSimilar, ItemStack::getAmount);
        }
        return changed;
    }

    /** Lo ofrecido se acaba de comprobar contra los inventarios en este mismo tick. */
    private void finish(Table t) {
        for (Table.Side s : t.sides) {
            // Solo con las dos ventanas delante: nadie apuesta sin estar viendolo.
            if (!viewing(s.player(), t)) {
                host.leave(t, "by", s.name);
                return;
            }
            if (refused(s.player(), s.offer.coins()) != null) {
                s.offer.setCoins(0);
                problem(t, "bet.lost-coins", s.name);
                return;
            }
        }
        if (!host.start(t)) {
            problem(t, "bet.no-arena", "");
        }
    }

    private void problem(Table t, String key, String who) {
        for (Table.Side s : t.sides) {
            messages.send(s.player(), key, Map.of("player", who));
            refuse(s.player());
        }
        t.handshake.changed(now());
        paint(t);
    }

    private static boolean viewing(Player p, Table t) {
        return p.getOpenInventory().getTopInventory().getHolder(false) instanceof BetMenu.Holder h && h.table() == t;
    }

    // final

    /** La ventana se cerro: si no fue para escribir las coins, se acaba. */
    public void closed(Player p, Table t) {
        if (!t.closed && !t.side(t.sideOf(p.getUniqueId())).prompting()) {
            String why = host.problem(p);
            host.leave(t, why == null ? "by" : why, p.getName());
        }
    }

    /** No hay nada que devolver: los objetos y las coins nunca salieron de su dueno. */
    public void close(Table t) {
        if (t.closed) {
            return;
        }
        t.closed = true;
        t.sides.forEach(s -> prompts.remove(s.id));
        if (!plugin.isEnabled()) {
            closeViews(t);
            return;
        }
        // En el tick siguiente: esto puede venir de un clic o de cerrar la ventana.
        Bukkit.getScheduler().runTask(plugin, () -> closeViews(t));
    }

    private static void closeViews(Table t) {
        for (Table.Side s : t.sides) {
            Player p = s.player();
            if (p != null && viewing(p, t)) {
                p.closeInventory();
            }
        }
    }
}
