package net.bowlmc.duels;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.bowlmc.duels.api.BowlDuelsApi;
import net.bowlmc.duels.arena.Arenas;
import net.bowlmc.duels.command.AdminCommand;
import net.bowlmc.duels.command.DuelCommand;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.domain.Ids;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.duel.Escrow;
import net.bowlmc.duels.gui.Screens;
import net.bowlmc.duels.hook.Combat;
import net.bowlmc.duels.hook.PvPManagerHook;
import net.bowlmc.duels.listener.ArenaListener;
import net.bowlmc.duels.listener.BetListener;
import net.bowlmc.duels.listener.ChatListener;
import net.bowlmc.duels.listener.PlayerListener;
import net.bowlmc.duels.loadout.Kits;
import net.bowlmc.duels.player.Locks;
import net.bowlmc.duels.player.Marks;
import net.bowlmc.duels.player.Prizes;
import net.bowlmc.duels.storage.DataThread;
import net.bowlmc.duels.storage.DuelStore;
import net.bowlmc.duels.storage.Unfinished;
import net.bowlmc.kit.config.ConfigFile;
import net.bowlmc.kit.data.Database;
import net.bowlmc.kit.hook.Money;
import net.bowlmc.kit.license.LicenseGuard;
import net.bowlmc.kit.menu.Menus;
import net.bowlmc.kit.text.MessageFiles;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class BowlDuelsPlugin extends JavaPlugin {
    /** Nombre del producto en las licencias. */
    private static final String PRODUCT = "BowlDuels";
    private static final long RETRY_TICKS = 20L * 60 * 5;

    private ConfigFile file;
    private Messages messages;
    /** Los del archivo, sin los nombres de los kits. */
    private Map<String, String> texts;
    private Kits kits;
    private DuelsConfig config;
    private Menus menus;
    private Database database;
    private DataThread data;
    private DuelManager duels;
    private Combat combat;

    @Override
    public void onEnable() {
        file = ConfigFile.of(this, "config.yml", "themes");
        file.load();
        texts = readTexts();
        messages = new Messages(texts, getLogger(), Map.of("kit", Kits.TEXT_KEY), smallCaps());
        if (!LicenseGuard.allows(this, PRODUCT, LicenseKey.PUBLIC, messages.plain("license.blocked", Map.of()))) {
            return;
        }
        config = DuelsConfig.from(file.values(), getLogger());
        Path folder = getDataFolder().toPath();
        database = Database.sqlite(folder.resolve("duels.db"));
        DuelStore store = new DuelStore(database);
        int stakes = store.returnStakes();
        if (stakes > 0) {
            getLogger().info("Objetos apostados en duelos cortados: " + stakes
                    + ". Su dueno los tiene en /duel premios.");
        }
        Unfinished unfinished = store.unfinished();
        data = new DataThread(this);
        Ids ids = new Ids(System::currentTimeMillis, unfinished.lastId());
        Marks marks = new Marks(this);
        Locks locks = new Locks();
        kits = new Kits(folder.resolve("kits.yml"), data, getLogger());
        kits.onChange(this::showTexts);
        showTexts();
        Arenas arenas = new Arenas(this, data, () -> config);
        Prizes prizes = new Prizes(this, data, store, marks, ids);
        Escrow escrow = new Escrow(this, data, store, Money.find(getLogger()));
        PvPManagerHook pvp = new PvPManagerHook(getServer().getPluginManager().getPlugin("PvPManager"), getLogger());
        combat = new Combat(pvp::inCombat, config.combatMillis());
        duels = new DuelManager(this, () -> config, messages, data, store, arenas, escrow, prizes, marks, locks,
                combat, pvp, ids, unfinished.states());
        pvp.silence(this, duels::inOpenDuel);

        menus = new Menus(this);
        Screens screens = new Screens(messages, duels, kits, prizes, () -> config, data, store);
        PlayerListener players = new PlayerListener(this, duels, combat, messages, () -> config, arenas.world());
        for (Listener l : List.of(players, new ArenaListener(arenas, duels, players, () -> config),
                new BetListener(duels.bets(), duels, combat), new ChatListener(duels.bets()))) {
            getServer().getPluginManager().registerEvents(l, this);
        }
        PluginCommand command = getCommand("duel");
        DuelCommand executor = new DuelCommand(messages, duels, screens,
                new AdminCommand(messages, kits, arenas, () -> config), this::reload);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        getServer().getServicesManager().register(BowlDuelsApi.class, api(arenas), this, ServicePriority.Normal);

        var scheduler = getServer().getScheduler();
        scheduler.runTaskTimer(this, duels::tick, DuelManager.PERIOD, DuelManager.PERIOD);
        scheduler.runTaskTimer(this, arenas::tick, 1L, 1L);
        scheduler.runTaskTimer(this, escrow::retry, RETRY_TICKS, RETRY_TICKS);
        long old = System.currentTimeMillis() - Duration.ofDays(config.keepDays()).toMillis();
        data.run(() -> store.purge(old));
        arenas.cleanAll();
        // Un tick despues ya han arrancado todos los plugins, tambien el de economia.
        scheduler.runTask(this, () -> duels.recover(unfinished));
        for (Player p : getServer().getOnlinePlayers()) {
            duels.join(p);
        }
    }

    @Override
    public void onDisable() {
        step(duels == null ? null : duels::close);
        step(menus);
        step(data);
        step(database);
    }

    /** Si un paso del cierre falla, los demas se hacen igual. */
    private void step(AutoCloseable part) {
        if (part == null) {
            return;
        }
        try {
            part.close();
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Fallo al cerrar", e);
        }
    }

    private BowlDuelsApi api(Arenas arenas) {
        return new BowlDuelsApi() {
            @Override
            public boolean inDuel(UUID player) {
                return duels.inOpenDuel(player);
            }

            @Override
            public boolean isArena(Location where) {
                return arenas.world().equals(where.getWorld());
            }
        };
    }

    /** Pone los textos del archivo y, con ellos, los nombres de los kits. */
    private void showTexts() {
        Map<String, String> all = new HashMap<>(texts);
        all.putAll(kits.texts());
        messages.replace(all, smallCaps());
    }

    private Map<String, String> readTexts() {
        return MessageFiles.load(getDataFolder().toPath(), this::getResource, file.values().getString("language"),
                getLogger());
    }

    private boolean smallCaps() {
        return file.values().getBoolean("small-caps");
    }

    /** Vuelve a leer config.yml y los textos. El mundo y el tamano de las arenas ya hechas no cambian. */
    private boolean reload() {
        if (!file.reload()) {
            return false;
        }
        texts = readTexts();
        showTexts();
        config = DuelsConfig.from(file.values(), getLogger());
        combat.setWindow(config.combatMillis());
        return true;
    }
}
