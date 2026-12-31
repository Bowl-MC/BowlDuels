package net.bowlmc.duels.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.bowlmc.duels.domain.Shortcuts;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.gui.Screens;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /duel para jugadores. Lo de admin ({@code kit}, {@code arena}, {@code salida}) lo lleva {@link AdminCommand}. */
public final class DuelCommand implements TabExecutor {
    static final String ADMIN = "bowlduels.admin";
    private static final List<String> WITH_PLAYER = List.of("retar", "aceptar", "rechazar");
    private static final List<String> ALONE = List.of("premios", "rendirse", "ayuda");
    private static final List<String> ADMIN_SUBS = List.of("kit", "arena", "salida", "anular", "recargar");

    private final Messages messages;
    private final DuelManager duels;
    private final Screens screens;
    private final AdminCommand admin;
    private final BooleanSupplier reload;

    public DuelCommand(Messages messages, DuelManager duels, Screens screens, AdminCommand admin,
            BooleanSupplier reload) {
        this.messages = messages;
        this.duels = duels;
        this.screens = screens;
        this.admin = admin;
        this.reload = reload;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = sub(sender, args);
        if (ADMIN_SUBS.contains(sub) && sender.hasPermission(ADMIN)) {
            admin(sender, sub, Arrays.copyOfRange(args, 1, args.length));
            return true;
        }
        if (!(sender instanceof Player p)) {
            messages.send(sender, "command.only-players", Map.of());
            return true;
        }
        if (args.length == 0) {
            if (!screens.main(p)) {
                help(p);
            }
        } else if (args.length == 1 && sub.equals("ayuda")) {
            help(p);
        } else if (args.length == 1 && sub.equals("premios")) {
            screens.prizes(p);
        } else if (args.length == 1 && sub.equals("rendirse")) {
            if (!duels.surrender(p)) {
                messages.send(p, "error.no-duel", Map.of());
            }
        } else if (args.length == 1 && !WITH_PLAYER.contains(sub)) {
            screens.challenge(p, args[0]);
        } else if (args.length == 2 && WITH_PLAYER.contains(sub)) {
            withPlayer(p, sub, args[1]);
        } else {
            help(p);
        }
        return true;
    }

    /**
     * La orden escrita. Si es el principio de una inofensiva ("prem") y no hay nadie conectado que se llame asi, esa.
     */
    private static String sub(CommandSender sender, String[] args) {
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length != 1 || WITH_PLAYER.contains(typed) || ALONE.contains(typed)) {
            return typed;
        }
        Player named = Bukkit.getPlayerExact(args[0]);
        if (named != null && !(sender instanceof Player p && !p.canSee(named))) {
            return typed;
        }
        List<String> commands = new ArrayList<>(WITH_PLAYER);
        commands.addAll(ALONE);
        if (sender.hasPermission(ADMIN)) {
            commands.addAll(ADMIN_SUBS);
        }
        String guess = Shortcuts.guess(typed, commands);
        return guess == null ? typed : guess;
    }

    private void withPlayer(Player p, String sub, String name) {
        if (sub.equals("retar")) {
            screens.challenge(p, name);
            return;
        }
        Player other = duels.target(p, name);
        if (other == null) {
            return;
        }
        if (sub.equals("aceptar")) {
            screens.answer(p, other);
        } else {
            duels.deny(p, other);
        }
    }

    private void admin(CommandSender sender, String sub, String[] args) {
        switch (sub) {
            case "recargar" -> messages.send(sender, reload.getAsBoolean() ? "command.reloaded"
                    : "command.reload-failed", Map.of());
            case "anular" -> {
                Player p = args.length == 1 ? Bukkit.getPlayerExact(args[0]) : null;
                messages.send(sender, p != null && duels.annul(p) ? "admin.annulled" : "admin.no-duel", Map.of());
            }
            default -> {
                if (sender instanceof Player p && duels.duelOpen(p.getUniqueId())) {
                    messages.send(p, "error.busy", Map.of());
                } else if (sender instanceof Player p) {
                    admin.run(p, sub, args);
                } else {
                    messages.send(sender, "command.only-players", Map.of());
                }
            }
        }
    }

    private void help(Player p) {
        messages.numbered("command.guide", Map.of()).forEach(p::sendMessage);
        if (p.hasPermission(ADMIN)) {
            messages.numbered("command.admin-help", Map.of()).forEach(p::sendMessage);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean isAdmin = sender.hasPermission(ADMIN);
        if (args.length == 1 || args.length == 2 && (WITH_PLAYER.contains(sub) || sub.equals("anular") && isAdmin)) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(sender) && !(sender instanceof Player p && !p.canSee(other))) {
                    out.add(other.getName());
                }
            }
        }
        if (args.length == 1) {
            out.addAll(WITH_PLAYER);
            out.addAll(ALONE);
            if (isAdmin) {
                out.addAll(ADMIN_SUBS);
            }
        } else if (isAdmin) {
            out.addAll(admin.complete(sub, Arrays.copyOfRange(args, 1, args.length)));
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
