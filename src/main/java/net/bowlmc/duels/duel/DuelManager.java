package net.bowlmc.duels.duel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Logger;
import net.bowlmc.duels.arena.Arena;
import net.bowlmc.duels.arena.Arenas;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.domain.Amounts;
import net.bowlmc.duels.domain.Ids;
import net.bowlmc.duels.domain.Movement;
import net.bowlmc.duels.domain.Movement.State;
import net.bowlmc.duels.domain.Requests;
import net.bowlmc.duels.domain.Snapshot;
import net.bowlmc.duels.domain.Surplus;
import net.bowlmc.duels.duel.Duel.Phase;
import net.bowlmc.duels.duel.Duel.Side;
import net.bowlmc.duels.hook.Combat;
import net.bowlmc.duels.hook.PvPManagerHook;
import net.bowlmc.duels.player.Bodies;
import net.bowlmc.duels.player.Items;
import net.bowlmc.duels.player.Locks;
import net.bowlmc.duels.player.Marks;
import net.bowlmc.duels.player.Prizes;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.DuelRow;
import net.bowlmc.duels.storage.DuelStore;
import net.bowlmc.duels.storage.Outcome;
import net.bowlmc.duels.storage.Prize;
import net.bowlmc.duels.storage.Unfinished;
import net.bowlmc.kit.item.ItemMark;
import net.bowlmc.kit.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Los duelos de principio a fin. Todo en el hilo principal. */
public final class DuelManager {
    /** Ticks entre un repaso y el siguiente. */
    public static final long PERIOD = 4L;
    public static final String ARENA_PERMISSION = "bowlduels.arena";
    /** Si los dos se van con menos de esto de diferencia, es que se ha caido la red. */
    private static final long BOTH_LEFT_MILLIS = 500;
    private static final long LIMIT_WARNING_MILLIS = 60_000;
    /** El archivo del jugador se guarda al salir: pasado esto ya esta escrito. */
    private static final long SAVED_TICKS = 40L;
    private static final int MAX_TRIES = 5;

    private final Plugin plugin;
    private final Logger logger;
    private final Supplier<DuelsConfig> config;
    private final Messages messages;
    private final DataThread data;
    private final DuelStore store;
    private final Arenas arenas;
    private final Escrow escrow;
    private final Prizes prizes;
    private final Marks marks;
    private final Locks locks;
    private final Combat combat;
    private final PvPManagerHook pvp;
    private final Ids ids;
    private final DuelLog log;
    private final ItemMark<Integer> kitMark;

    private final Requests<Terms> requests = new Requests<>();
    private final Map<UUID, Duel> duels = new HashMap<>();
    private final List<Duel> queue = new ArrayList<>();
    /** Ultimo duelo de cada uno que aun no consta como devuelto en la base de datos. */
    private final Map<UUID, Long> pending;
    /** A quien estamos moviendo nosotros ahora mismo. */
    private final Set<UUID> moving = new HashSet<>();
    private UUID restoring;
    private int ticks;

    public DuelManager(Plugin plugin, Supplier<DuelsConfig> config, Messages messages, DataThread data,
            DuelStore store, Arenas arenas, Escrow escrow, Prizes prizes, Marks marks, Locks locks, Combat combat,
            PvPManagerHook pvp, Ids ids, Map<UUID, Long> pending) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.config = config;
        this.messages = messages;
        this.data = data;
        this.store = store;
        this.arenas = arenas;
        this.escrow = escrow;
        this.prizes = prizes;
        this.marks = marks;
        this.locks = locks;
        this.combat = combat;
        this.pvp = pvp;
        this.ids = ids;
        this.log = new DuelLog(plugin.getDataFolder().toPath().resolve("duels.log"), data);
        this.kitMark = ItemMark.number("bowlduels", "kit");
        this.pending = new HashMap<>(pending);
        arenas.onFree(this::pump);
    }

    public static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    // preguntas

    /** El duelo en el que esta peleando, o null. Ya no cuenta quien ha recuperado lo suyo. */
    public Duel active(UUID player) {
        Duel d = duels.get(player);
        return d != null && d.inside() && !d.side(player).returned ? d : null;
    }

    public boolean inDuel(UUID player) {
        return active(player) != null;
    }

    /** Tambien quien ha recuperado lo suyo y aun no se ha cerrado el duelo: por ejemplo, mientras se desconecta. */
    public boolean inOpenDuel(UUID player) {
        Duel d = duels.get(player);
        return d != null && d.inside();
    }

    /** Esta en una arena y todavia no (o ya no) puede hacer nada. */
    public boolean still(UUID player) {
        Duel d = active(player);
        return locks.isLocked(player) || d != null && d.phase != Phase.FIGHT;
    }

    /** Puede ordenar su inventario: peleando y tambien en la cuenta atras, con el kit ya puesto. */
    public boolean canSort(UUID player) {
        Duel d = active(player);
        return !locks.isLocked(player) && (d == null || d.phase == Phase.FIGHT || d.phase == Phase.COUNTDOWN);
    }

    /** Tiene un duelo en marcha, aunque sea esperando arena. */
    public boolean duelOpen(UUID player) {
        return duels.containsKey(player) || locks.isLocked(player);
    }

    public boolean locked(UUID player) {
        return locks.isLocked(player);
    }

    /** Si {@code a} y {@code b} estan peleando ahora entre ellos. */
    public boolean fighting(UUID a, UUID b) {
        Duel d = duels.get(a);
        return d != null && d.phase == Phase.FIGHT && !a.equals(b) && d.has(b);
    }

    /** Se le esta devolviendo lo suyo, tambien el modo de juego que tenia. */
    public boolean isRestoring(UUID player) {
        return player.equals(restoring);
    }

    public boolean isMoving(UUID player) {
        return moving.contains(player);
    }

    public ItemMark<Integer> kitMark() {
        return kitMark;
    }

    // retos

    /** El jugador conectado con ese nombre, o null (y se avisa). A uno oculto se le trata como desconectado. */
    public Player target(Player p, String name) {
        Player other = Bukkit.getPlayerExact(name);
        if (other == null || !p.canSee(other)) {
            messages.send(p, "error.offline", Map.of("player", name));
            return null;
        }
        if (other.equals(p)) {
            messages.send(p, "error.self", Map.of());
            return null;
        }
        return other;
    }

    /** Por que no puede pelear ahora (final de la clave del texto), o null si puede. */
    private String problem(Player p) {
        if (duels.containsKey(p.getUniqueId()) || locks.isLocked(p.getUniqueId())) {
            return "busy";
        }
        return notReady(p);
    }

    private String notReady(Player p) {
        if (combat.test(p, now())) {
            return "combat";
        }
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
            return "state";
        }
        if (config.get().closedWorlds().contains(p.getWorld().getName()) || p.getWorld().equals(arenas.world())) {
            return "world";
        }
        return pvp.pvpEnabled(p) ? null : "pvp";
    }

    /** Si los dos pueden pelear. Si no, se le dice a {@code p}. */
    public boolean canDuel(Player p, Player other) {
        String mine = problem(p);
        String theirs = mine == null ? problem(other) : null;
        if (mine != null) {
            messages.send(p, "error." + mine, Map.of());
        } else if (theirs != null) {
            messages.send(p, "error.other-" + theirs, Map.of("player", other.getName()));
        } else if (!arenas.anyUsable()) {
            messages.send(p, "error.no-arenas", Map.of());
        } else {
            return true;
        }
        return false;
    }

    /** Si puede apostar eso. Si no, se le dice. */
    public boolean canBet(Player p, long bet) {
        DuelsConfig c = config.get();
        String error = null;
        if (bet == 0) {
            return true;
        }
        if (!betsOpen()) {
            error = "bet.closed";
        } else if (bet < c.minBet()) {
            error = "bet.min";
        } else if (bet > c.maxBet()) {
            error = "bet.max";
        } else if (escrow.balance(p.getUniqueId()) < bet) {
            error = "bet.not-enough";
        }
        if (error != null) {
            messages.send(p, error, Map.of("min", Amounts.format(c.minBet()), "max", Amounts.format(c.maxBet()),
                    "bet", Amounts.format(bet), "balance", Amounts.format(escrow.balance(p.getUniqueId()))));
        }
        return error == null;
    }

    public boolean betsOpen() {
        return config.get().bets() && escrow.available();
    }

    public long balance(Player p) {
        return escrow.balance(p.getUniqueId());
    }

    /** El reto que {@code from} le ha hecho a {@code to}, si sigue en pie. */
    public Optional<Terms> request(UUID from, UUID to) {
        return requests.get(from, to, now());
    }

    /** Condiciones de un duelo con inventario propio: lo que lleva ahora. */
    public static Terms ownTerms(Player p, long bet) {
        ItemStack[] shown = Items.copy(p.getInventory().getContents());
        return new Terms(null, bet, shown, Items.count(Items.present(shown)));
    }

    public void send(Player from, Player to, Terms terms) {
        if (!canDuel(from, to) || !canBet(from, terms.bet())) {
            return;
        }
        long wait = config.get().requestMillis();
        requests.put(from.getUniqueId(), to.getUniqueId(), terms, now() + wait);
        Map<String, String> args = args(terms, "player", to.getName(), "seconds", String.valueOf(wait / 1000));
        messages.send(from, "request.sent", args);
        Map<String, String> who = args(terms, "player", from.getName());
        messages.send(to, "request.received", who);
        if (terms.own()) {
            messages.send(to, "request.own-warning", who);
        }
        to.sendMessage(button("request.accept", "/duel aceptar " + from.getName(), who).append(Component.text("  "))
                .append(button("request.deny", "/duel rechazar " + from.getName(), who)));
        sound(to, "block.note_block.bell", 1.2f);
    }

    private Component button(String key, String command, Map<String, String> args) {
        return messages.plain(key, args).clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(messages.plain(key + "-hover", args).asHoverEvent());
    }

    /** Argumentos con las condiciones: kit y apuesta. */
    public Map<String, String> args(Terms t, String... more) {
        Map<String, String> out = new HashMap<>();
        out.put("kit", t.own() ? messages.text("word.own") : t.kit().name());
        out.put("bet", t.bet() == 0 ? messages.text("word.no-bet") : Amounts.format(t.bet()) + " "
                + messages.text("word.coins"));
        for (int i = 0; i < more.length; i += 2) {
            out.put(more[i], more[i + 1]);
        }
        return out;
    }

    public void deny(Player p, Player from) {
        if (requests.take(from.getUniqueId(), p.getUniqueId(), now()).isEmpty()) {
            messages.send(p, "request.none", Map.of("player", from.getName()));
            return;
        }
        messages.send(p, "request.denied", Map.of("player", from.getName()));
        messages.send(from, "request.was-denied", Map.of("player", p.getName()));
    }

    /** {@code p} confirma las condiciones que ha visto. Si el reto ya es otro, no vale. */
    public void confirm(Player p, Player from, Terms seen) {
        if (request(from.getUniqueId(), p.getUniqueId()).orElse(null) != seen) {
            messages.send(p, "request.none", Map.of("player", from.getName()));
            return;
        }
        if (!canDuel(p, from) || !canBet(p, seen.bet())) {
            return;
        }
        if (escrow.balance(from.getUniqueId()) < seen.bet()) {
            messages.send(p, "bet.other-not-enough", Map.of("player", from.getName()));
            return;
        }
        requests.forget(p.getUniqueId());
        requests.forget(from.getUniqueId());
        Duel d = new Duel(ids.next(), seen, new Side(from, seen.promised()),
                new Side(p, seen.own() ? Items.count(Items.present(p.getInventory().getContents())) : null));
        if (seen.own() && changed(d, from, p)) {
            return;
        }
        duels.put(from.getUniqueId(), d);
        duels.put(p.getUniqueId(), d);
        charge(d);
    }

    /** Con inventario propio: si a alguno le falta algo de lo que llevaba al confirmar. Se avisa a los dos. */
    private boolean changed(Duel d, Player a, Player b) {
        for (Player p : List.of(a, b)) {
            Side s = d.side(p.getUniqueId());
            if (Surplus.missing(s.promised, Items.count(Items.present(p.getInventory().getContents())))) {
                tell(d, "cancel.changed", Map.of("player", p.getName()));
                return true;
            }
        }
        return false;
    }

    // coins

    private void charge(Duel d) {
        List<Movement> charges = new ArrayList<>();
        if (d.terms.bet() > 0) {
            for (Side s : d.sides) {
                charges.add(Movement.of(ids.next(), d.id, s.id, s.name, -d.terms.bet()));
            }
        }
        DuelRow row = new DuelRow(d.id, d.sides[0].id, d.sides[0].name, d.sides[1].id, d.sides[1].name,
                d.own() ? null : d.terms.kit().name(), d.terms.bet());
        d.charging = true;
        data.run(() -> {
            store.create(row, charges);
            return null;
        }, saved -> {
            if (d.cancelled != null) {
                // Aun no se ha cobrado nada.
                d.charging = false;
                cancel(d, d.cancelled, d.cancelledArgs);
                return;
            }
            escrow.run(charges, done -> {
                d.charging = false;
                d.held.addAll(done);
                if (d.cancelled != null || done.size() < charges.size()) {
                    cancel(d, d.cancelled != null ? d.cancelled : "cancel.coins", d.cancelledArgs);
                } else {
                    enqueue(d);
                }
            });
        }, () -> {
            d.charging = false;
            forget(d);
            tell(d, "cancel.error", Map.of());
        });
    }

    private List<Movement> refunds(Duel d) {
        return d.held.stream().map(m -> Movement.of(ids.next(), d.id, m.player(), m.name(), -m.amount())).toList();
    }

    // cola

    private void enqueue(Duel d) {
        d.phase = Phase.WAITING;
        queue.add(d);
        pump();
        int at = queue.indexOf(d);
        if (at >= 0) {
            tell(d, "queue.waiting", Map.of("position", String.valueOf(at + 1)));
        }
    }

    /** Mete en las arenas libres a los primeros de la cola que puedan pelear ya. */
    private void pump() {
        for (Duel d : List.copyOf(queue)) {
            if (!ready(d)) {
                continue;
            }
            Arena a = arenas.reserve();
            if (a == null) {
                return;
            }
            queue.remove(d);
            d.arena = a;
            d.phase = Phase.ENTERING;
            arenas.loadChunks(a, () -> enter(d));
        }
    }

    private boolean ready(Duel d) {
        boolean ok = true;
        for (Side s : d.sides) {
            Player p = s.player();
            String why = p == null ? "state" : notReady(p);
            if (why != null) {
                ok = false;
                if (p != null && !s.warned && arenas.all().stream().anyMatch(a -> a.state() == Arena.State.FREE)) {
                    s.warned = true;
                    messages.send(p, "queue.not-ready", Map.of());
                    messages.send(p, "error." + why, Map.of());
                }
            }
        }
        return ok;
    }

    // entrada

    /** La arena esta cargada: se guarda como estan los dos. */
    private void enter(Duel d) {
        if (d.phase != Phase.ENTERING) {
            return;
        }
        if (!ready(d)) {
            Arena a = d.arena;
            d.arena = null;
            d.phase = Phase.WAITING;
            queue.addFirst(d);
            arenas.release(a);
            return;
        }
        Player a = d.sides[0].player();
        Player b = d.sides[1].player();
        if (d.own() && changed(d, a, b)) {
            cancel(d, null, Map.of());
            return;
        }
        snapshot(d, 0);
    }

    private void snapshot(Duel d, int tries) {
        Map<UUID, byte[]> pre = new HashMap<>();
        for (Side s : d.sides) {
            Player p = s.player();
            locks.lock(s.id);
            s.pre = Bodies.read(p);
            s.items = Items.copy(p.getInventory().getContents());
            pre.put(s.id, s.pre.write());
        }
        data.run(() -> {
            store.begin(d.id, d.arena.name(), pre);
            return null;
        }, saved -> {
            if (d.phase != Phase.ENTERING) {
                return;
            }
            // Otro plugin puede haberles dado algo mientras se guardaba.
            boolean same = Arrays.stream(d.sides).allMatch(s -> Arrays.equals(s.items,
                    Items.copy(s.player().getInventory().getContents())));
            if (!same && tries < MAX_TRIES) {
                snapshot(d, tries + 1);
            } else if (!same) {
                cancel(d, "cancel.error", Map.of());
            } else {
                place(d);
            }
        }, () -> cancel(d, "cancel.error", Map.of()));
    }

    /** Ya esta guardado: desde aqui se les toca. Todo en el mismo tick. */
    private void place(Duel d) {
        for (int i = 0; i < 2; i++) {
            Player p = d.sides[i].player();
            if (p.isDead() || !move(p, d.arena.spawn(arenas.world(), i))) {
                for (Side s : d.sides) {
                    Location back = Bodies.location(s.pre.place());
                    if (s.player().getWorld().equals(arenas.world()) && back != null) {
                        move(s.player(), back);
                    }
                }
                cancel(d, "cancel.error", Map.of());
                return;
            }
        }
        for (Side s : d.sides) {
            Player p = s.player();
            marks.entered(p, d.id);
            pending.put(s.id, d.id);
            if (!d.own()) {
                ItemStack[] items = Items.copy(d.terms.kit().items());
                Items.present(items).forEach(i -> kitMark.set(i, 1));
                p.getInventory().setContents(items);
                p.getInventory().setHeldItemSlot(0);
                p.setTotalExperience(0);
                p.setLevel(0);
                p.setExp(0);
            }
            Bodies.ready(p);
            locks.unlock(s.id);
        }
        d.phase = Phase.COUNTDOWN;
        d.since = now();
        tell(d, "fight.start", args(d.terms));
    }

    private boolean move(Player p, Location to) {
        moving.add(p.getUniqueId());
        try {
            return Bodies.move(p, to);
        } finally {
            moving.remove(p.getUniqueId());
        }
    }

    // paso del tiempo

    public void tick() {
        long now = now();
        for (Duel d : new LinkedHashSet<>(duels.values())) {
            step(d, now);
        }
        if (++ticks % 5 == 0) {
            requests.purge(now);
            combat.purge(now);
            pump();
            strangers();
        }
    }

    private void step(Duel d, long now) {
        long passed = now - d.since;
        switch (d.phase) {
            case COUNTDOWN -> {
                int left = config.get().countdownSeconds() - (int) (passed / 1000);
                if (left <= 0) {
                    d.phase = Phase.FIGHT;
                    d.since = now;
                    title(d, "fight.go", Map.of(), "entity.ender_dragon.growl", 1.6f);
                } else if (left != d.shownSecond) {
                    d.shownSecond = left;
                    title(d, "fight.count", Map.of("seconds", String.valueOf(left)), "block.note_block.hat", 1.2f);
                }
            }
            case FIGHT -> fightStep(d, passed);
            case ENDING -> {
                if (!d.announced && (d.leftAt == 0 || now - d.leftAt >= BOTH_LEFT_MILLIS)) {
                    announce(d);
                }
                if (d.announced && passed >= config.get().endMillis()) {
                    settle(d);
                }
            }
            default -> { }
        }
    }

    private void fightStep(Duel d, long passed) {
        for (int i = 0; i < 2; i++) {
            Player p = d.sides[i].player();
            if (p == null) {
                continue;
            }
            Location l = p.getLocation();
            if (!l.getWorld().equals(arenas.world()) || !d.arena.contains(l)) {
                if (l.getWorld().equals(arenas.world()) && d.arena.box().below(l.getY())) {
                    finish(d, 1 - i, "void");
                    return;
                }
                move(p, d.arena.spawn(arenas.world(), i));
            }
        }
        long left = config.get().limitMillis() - passed;
        if (left <= 0) {
            finish(d, -1, "limit");
        } else if (left <= LIMIT_WARNING_MILLIS && !d.warnedLimit) {
            d.warnedLimit = true;
            tell(d, "fight.last-minute", Map.of());
        }
    }

    /** En el mundo de las arenas solo esta quien pelea. */
    private void strangers() {
        for (Player p : arenas.world().getPlayers()) {
            if (!inDuel(p.getUniqueId()) && !locks.isLocked(p.getUniqueId())
                    && (marks.place(p) != null || !p.hasPermission(ARENA_PERMISSION))) {
                sendOut(p);
            }
        }
    }

    /** Lo lleva a donde estaba, o a la salida si no se sabe. */
    private void sendOut(Player p) {
        Snapshot.Place place = marks.place(p);
        Location to = place == null ? null : Bodies.location(place);
        if (move(p, to == null ? arenas.exit() : to)) {
            marks.arrived(p);
        }
    }

    // final

    /** Un golpe mortal, el vacio o cualquier otra muerte dentro de la arena. */
    public void death(Player p) {
        Duel d = duels.get(p.getUniqueId());
        if (d != null) {
            finish(d, 1 - d.sideOf(p.getUniqueId()), "death");
        }
    }

    public boolean surrender(Player p) {
        Duel d = duels.get(p.getUniqueId());
        if (d == null) {
            return false;
        }
        if (!d.inside()) {
            cancel(d, "cancel.by", Map.of("player", p.getName()));
        } else {
            finish(d, 1 - d.sideOf(p.getUniqueId()), "surrender");
        }
        return true;
    }

    /** Un admin lo para: no gana nadie. */
    public boolean annul(Player p) {
        Duel d = duels.get(p.getUniqueId());
        if (d == null) {
            return false;
        }
        if (!d.inside()) {
            cancel(d, "cancel.staff", Map.of());
        } else {
            finish(d, -1, "staff");
        }
        return true;
    }

    /** @param winner -1 si no gana nadie */
    private void finish(Duel d, int winner, String reason) {
        if (d.phase != Phase.COUNTDOWN && d.phase != Phase.FIGHT) {
            return;
        }
        d.phase = Phase.ENDING;
        d.since = now();
        d.winner = winner;
        d.reason = reason;
        for (Side s : d.sides) {
            Player p = s.player();
            if (p != null && !s.left) {
                p.closeInventory();
                Bodies.ready(p);
            }
        }
        if (d.leftAt == 0) {
            announce(d);
        }
    }

    private void announce(Duel d) {
        d.announced = true;
        for (int i = 0; i < 2; i++) {
            Player p = d.sides[i].player();
            if (p == null) {
                continue;
            }
            Map<String, String> args = args(d.terms, "player", d.sides[1 - i].name,
                    "won", Amounts.format(d.terms.bet() * 2), "lost", Amounts.format(d.terms.bet()));
            String key = d.winner < 0 ? "end.draw" : d.winner == i ? "end.won" : "end.lost";
            show(p, key, args);
            messages.send(p, d.winner < 0 ? "end.reason-" + d.reason : key + "-chat", args);
            if (d.winner >= 0 && d.terms.bet() > 0) {
                messages.send(p, key + "-coins", args);
            }
            if (d.winner >= 0 && d.own()) {
                messages.send(p, key + "-items", args);
            }
            sound(p, d.winner == i ? "ui.toast.challenge_complete" : "block.beacon.deactivate", 1f);
        }
        log.done(d);
    }

    /** Devuelve a cada uno lo suyo y guarda el resultado. Se puede repetir mientras no se haya cerrado. */
    private void settle(Duel d) {
        d.phase = Phase.SETTLING;
        if (!d.announced) {
            announce(d);
        }
        if (d.payments == null) {
            Side w = d.winner < 0 ? null : d.sides[d.winner];
            d.payments = w == null ? refunds(d) : d.held.isEmpty() ? List.of()
                    : List.of(Movement.of(ids.next(), d.id, w.id, w.name, d.terms.bet() * 2));
            d.ground.addAll(collect(d));
        }
        if (d.own()) {
            settleOwn(d);
            return;
        }
        for (Side s : d.sides) {
            Player p = s.player();
            if (p != null && !s.returned) {
                giveBack(d, s, p);
                sendOut(p);
            }
        }
        for (int i = 0; i < 2; i++) {
            int side = i;
            prizes.keep(d.sides[i].id, d.ground.stream().filter(l -> l.owner() == side).map(Spoils.Loose::item)
                    .toList());
        }
        commit(d, Map.of(), List.of(), () -> { }, () -> { });
    }

    private void settleOwn(Duel d) {
        ItemStack[][] before = new ItemStack[2][];
        ItemStack[][] now = new ItemStack[2][];
        for (int i = 0; i < 2; i++) {
            Side s = d.sides[i];
            Player p = s.player();
            before[i] = s.items;
            if (p != null) {
                locks.lock(s.id);
                p.closeInventory();
            }
            now[i] = s.left ? s.leftWith : Items.copy(p.getInventory().getContents());
            s.counted = now[i];
        }
        Spoils spoils = Spoils.split(before, now, d.ground, d.winner);
        Snapshot[] results = new Snapshot[2];
        Map<UUID, byte[]> bytes = new HashMap<>();
        List<Prize> leftovers = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Side s = d.sides[i];
            results[i] = s.pre.withItems(ItemStack.serializeItemsAsBytes(spoils.contents()[i]));
            bytes.put(s.id, results[i].write());
            leftovers.addAll(prizes.prepare(d.id, s.id, spoils.prizes().get(i)));
        }
        commit(d, bytes, leftovers, () -> {
            for (int i = 0; i < 2; i++) {
                Player p = d.sides[i].player();
                if (p != null) {
                    receive(p, d.id, results[i]);
                    d.sides[i].returned = true;
                    locks.unlock(d.sides[i].id);
                }
            }
            prizes.show(leftovers);
            for (int i = 0; i < 2; i++) {
                if (!spoils.prizes().get(i).isEmpty() && d.sides[i].player() != null) {
                    prizeNotice(d.sides[i].player(), spoils.prizes().get(i).size());
                }
            }
        }, () -> {
            // No se ha podido guardar: cada uno sigue con lo suyo y al arrancar se devuelven las coins.
            Spoils own = Spoils.split(before, now, d.ground, -1);
            for (int i = 0; i < 2; i++) {
                Player p = d.sides[i].player();
                prizes.keep(d.sides[i].id, own.prizes().get(i));
                if (p != null) {
                    receive(p, d.id, d.sides[i].pre.withItems(
                            ItemStack.serializeItemsAsBytes(own.contents()[i])));
                    locks.unlock(d.sides[i].id);
                    messages.send(p, "cancel.error", Map.of());
                }
            }
        });
    }

    /** Guarda el resultado y, solo entonces, llama a {@code apply}, paga y cierra. */
    private void commit(Duel d, Map<UUID, byte[]> results, List<Prize> leftovers, Runnable apply,
            Runnable failed) {
        Outcome o = new Outcome(d.id, d.winner < 0 ? null : d.sides[d.winner].id, d.reason, results, leftovers,
                d.payments, false);
        data.run(() -> {
            store.finish(o);
            return null;
        }, saved -> {
            if (d.phase != Phase.SETTLING) {
                return;
            }
            if (d.own() && touched(d) && ++d.settleTries <= MAX_TRIES) {
                settleOwn(d);
                return;
            }
            apply.run();
            close(d);
            escrow.run(d.payments, done -> { });
        }, () -> {
            failed.run();
            close(d);
        });
    }

    /** Si otro plugin ha cambiado el inventario de alguien mientras se guardaba: hay que repetir la cuenta. */
    private boolean touched(Duel d) {
        for (Side s : d.sides) {
            Player p = s.player();
            if (p != null && !s.left && s.counted != null
                    && !Arrays.equals(s.counted, Items.copy(p.getInventory().getContents()))) {
                return true;
            }
        }
        return false;
    }

    private void close(Duel d) {
        forget(d);
        if (!data.isClosing()) {
            arenas.clean(d.arena);
        }
    }

    private void forget(Duel d) {
        d.phase = Phase.CLOSED;
        queue.remove(d);
        for (Side s : d.sides) {
            duels.remove(s.id, d);
            locks.unlock(s.id);
        }
    }

    /** Duelo que no llega a empezar: nadie ha sido tocado. {@code key} null si ya se ha avisado. */
    private void cancel(Duel d, String key, Map<String, String> args) {
        if (d.charging) {
            // Se esta cobrando: se anula en cuanto se sepa que se ha cobrado.
            d.cancelled = key;
            d.cancelledArgs = args;
            return;
        }
        if (d.phase != Phase.WAITING && d.phase != Phase.ENTERING) {
            return;
        }
        forget(d);
        if (key != null) {
            tell(d, key, args);
        }
        List<Movement> back = refunds(d);
        Outcome o = new Outcome(d.id, null, key == null ? "cancel.changed" : key, Map.of(), List.of(), back, true);
        data.run(() -> {
            store.finish(o);
            return null;
        }, saved -> escrow.run(back, done -> { }), () -> { });
        if (d.arena != null && !data.isClosing()) {
            arenas.release(d.arena);
        }
    }

    /** Recoge del suelo de la arena lo que no es del kit: objetos, flechas y tridentes. */
    private List<Spoils.Loose> collect(Duel d) {
        List<Spoils.Loose> out = new ArrayList<>();
        for (Entity e : arenas.entities(d.arena)) {
            ItemStack item = null;
            UUID owner = null;
            if (e instanceof Item i) {
                item = i.getItemStack();
                owner = i.getThrower();
            } else if (e instanceof AbstractArrow a && a.getPickupStatus() == AbstractArrow.PickupStatus.ALLOWED) {
                item = a.getItemStack();
                owner = a.getOwnerUniqueId();
            }
            if (item == null || item.isEmpty() || kitMark.get(item).isPresent()) {
                continue;
            }
            out.add(new Spoils.Loose(item.clone(), owner != null && d.has(owner) ? d.sideOf(owner) : nearest(d, e)));
            e.remove();
        }
        return out;
    }

    private static int nearest(Duel d, Entity e) {
        Player a = d.sides[0].player();
        Player b = d.sides[1].player();
        if (a == null || b == null || !a.getWorld().equals(e.getWorld()) || !b.getWorld().equals(e.getWorld())) {
            return a == null ? 1 : 0;
        }
        return a.getLocation().distanceSquared(e.getLocation()) <= b.getLocation().distanceSquared(e.getLocation())
                ? 0 : 1;
    }

    /** Fin de un duelo con kit para uno: fuera el kit y vuelta a lo suyo. No lo mueve de sitio. */
    private void giveBack(Duel d, Side s, Player p) {
        p.closeInventory();
        List<ItemStack> given = Items.present(p.getInventory().getContents()).stream()
                .filter(i -> kitMark.get(i).isEmpty()).toList();
        Items.Packed packed = Items.add(s.items, given);
        put(p, d.id, s.pre, packed.contents());
        s.returned = true;
        prizes.keep(s.id, packed.rest());
    }

    private void receive(Player p, long duel, Snapshot s) {
        put(p, duel, s, Bodies.items(s));
        sendOut(p);
    }

    /** Inventario, vida y marcas a la vez: van juntos en el archivo del jugador. */
    private void put(Player p, long duel, Snapshot s, ItemStack[] contents) {
        noPearls(p);
        // El juego recuerda unos segundos al ultimo que le pego: una muerte ya fuera se le apuntaria al rival.
        p.setKiller(null);
        p.getInventory().setContents(contents);
        restoring = p.getUniqueId();
        try {
            Bodies.restoreVitals(p, s);
        } finally {
            restoring = null;
        }
        marks.returned(p, duel);
        marks.place(p, s.place());
    }

    /** Una perla en el aire lo devolveria a la arena. */
    private static void noPearls(Player p) {
        p.getEnderPearls().forEach(Entity::remove);
    }

    // entrar y salir del servidor

    /** Antes que nadie: despues, el plugin de combate podria matarlo y soltar sus cosas. */
    public void quit(Player p) {
        UUID id = p.getUniqueId();
        requests.forget(id);
        locks.unlock(id);
        prizes.quit(p);
        Duel d = duels.get(id);
        if (d == null) {
            settled(p);
            return;
        }
        if (!d.inside()) {
            cancel(d, "cancel.left", Map.of("player", p.getName()));
            settled(p);
            return;
        }
        Side s = d.side(id);
        if (d.phase == Phase.COUNTDOWN || d.phase == Phase.FIGHT) {
            d.leftAt = now();
            finish(d, 1 - d.sideOf(id), "left");
        } else if (d.phase == Phase.ENDING && d.leftAt > 0 && !d.announced && !s.left) {
            d.winner = -1;
            d.reason = "network";
        }
        if (!d.own() && !s.returned) {
            giveBack(d, s, p);
        } else if (d.own() && !s.left) {
            p.closeInventory();
            noPearls(p);
            s.leftWith = Items.copy(p.getInventory().getContents());
        }
        s.left = true;
        settled(p);
    }

    /** Si su archivo, que se guarda ahora, ya lleva lo del ultimo duelo, se apunta. */
    private void settled(Player p) {
        UUID id = p.getUniqueId();
        long last = marks.lastReturned(p);
        Long open = pending.get(id);
        if (open != null && last >= open) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (pending.remove(id, open)) {
                    data.run(() -> store.settled(id, open));
                }
            }, SAVED_TICKS);
        }
    }

    public void join(Player p) {
        UUID id = p.getUniqueId();
        Duel d = duels.get(id);
        Long open = pending.get(id);
        if (d != null && d.inside() && d.own() && !d.side(id).returned) {
            // Ha vuelto antes de que se cierre el duelo que dejo: el resultado le llega al guardarse.
            locks.lock(id);
        } else if (open != null && marks.lastReturned(p) < open) {
            recoverState(p, open);
        } else {
            if (open != null) {
                pending.remove(id);
                data.run(() -> store.settled(id, open));
            }
            if (marks.hasOpenDuel(p)) {
                lostState(p);
            }
            if (marks.place(p) != null) {
                sendOut(p);
            }
        }
        prizes.load(p, n -> {
            if (n > 0) {
                prizeNotice(p, n);
            }
        });
    }

    private void prizeNotice(Player p, int n) {
        messages.send(p, "prizes.waiting", Map.of("count", String.valueOf(n)));
        p.sendMessage(button("prizes.open", "/duel premios", Map.of()));
    }

    /** Su archivo es de antes del final de ese duelo: se le pone lo guardado. */
    private void recoverState(Player p, long duel) {
        UUID id = p.getUniqueId();
        locks.lock(id);
        data.run(() -> Optional.ofNullable(store.state(duel, id)), found -> {
            locks.unlock(id);
            Player back = Bukkit.getPlayer(id);
            if (back == null || marks.lastReturned(back) >= duel) {
                return;
            }
            if (found.isEmpty()) {
                lostState(back);
                return;
            }
            receive(back, duel, Snapshot.read(found.get()));
            messages.send(back, "recovered", Map.of());
            logger.info("Devuelto a " + back.getName() + " su estado del duelo " + duel + ".");
        }, () -> logger.severe("No se ha podido leer el estado de " + p.getName() + " del duelo " + duel
                + ": se queda bloqueado. Que salga y vuelva a entrar."));
    }

    /** Su archivo dice que estaba en un duelo del que no hay datos (se borro la base): se le quita lo del kit. */
    private void lostState(Player p) {
        logger.severe(p.getName() + " (" + p.getUniqueId() + ") salio dentro de un duelo del que no hay datos. Si"
                + " echa en falta algo, estara en una copia de la base de datos de los duelos.");
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            if (kitMark.get(items[i]).isPresent()) {
                p.getInventory().setItem(i, null);
            }
        }
        marks.forgetDuel(p);
    }

    // arrancar y apagar

    /** Anula los duelos que corto una caida y devuelve sus coins. */
    public void recover(Unfinished u) {
        if (!u.movements().isEmpty() && !escrow.available()) {
            logger.severe("Hay coins de duelos por devolver y no hay plugin de economia. Se hara cuando lo haya.");
            return;
        }
        Set<Long> open = new HashSet<>(u.duels());
        List<Movement> changed = new ArrayList<>();
        List<Movement> pay = new ArrayList<>();
        for (Movement m : u.movements()) {
            Movement now = m.recover(escrow.balance(m.player()));
            changed.add(now);
            if (now.takes() && now.state() == State.DONE && open.contains(m.duel())) {
                Movement back = Movement.of(ids.next(), m.duel(), m.player(), m.name(), -m.amount());
                changed.add(back);
                pay.add(back);
            } else if (now.state() == State.QUEUED) {
                pay.add(now);
            }
        }
        if (open.isEmpty() && changed.isEmpty()) {
            return;
        }
        logger.info("Duelos cortados: " + open.size() + ". Devoluciones de coins: " + pay.size() + ".");
        data.run(() -> {
            store.recover(open, changed);
            return null;
        }, saved -> escrow.run(pay, done -> { }), () -> { });
    }

    /** El servidor se apaga bien: cada uno se va con lo suyo y los duelos a medias se anulan. */
    public void close() {
        data.closing();
        for (Duel d : new LinkedHashSet<>(duels.values())) {
            switch (d.phase) {
                case WAITING, ENTERING -> cancel(d, "cancel.shutdown", Map.of());
                case COUNTDOWN, FIGHT -> {
                    finish(d, -1, "shutdown");
                    settle(d);
                }
                case ENDING, SETTLING -> settle(d);
                default -> { }
            }
        }
        escrow.close();
    }

    // avisos

    private void tell(Duel d, String key, Map<String, String> args) {
        for (Side s : d.sides) {
            Player p = s.player();
            if (p != null) {
                messages.send(p, key, args);
            }
        }
    }

    private void title(Duel d, String key, Map<String, String> args, String sound, float pitch) {
        for (Side s : d.sides) {
            Player p = s.player();
            if (p != null) {
                show(p, key, args);
                sound(p, sound, pitch);
            }
        }
    }

    private void show(Player p, String key, Map<String, String> args) {
        p.showTitle(Title.title(messages.plain(key + ".title", args), messages.plain(key + ".subtitle", args)));
    }

    private static void sound(Player p, String sound, float pitch) {
        p.playSound(p.getLocation(), sound, 0.8f, pitch);
    }
}
