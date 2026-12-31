package net.bowlmc.duels.listener;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.duel.Duel;
import net.bowlmc.duels.duel.DuelManager;
import net.bowlmc.duels.hook.Combat;
import net.bowlmc.kit.menu.Menu;
import net.bowlmc.kit.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Lo que pueden y no pueden hacer los jugadores: los de un duelo, y los de fuera con las arenas. */
public final class PlayerListener implements Listener {
    private final Plugin plugin;
    private final DuelManager duels;
    private final Combat combat;
    private final Messages messages;
    private final Supplier<DuelsConfig> config;
    private final org.bukkit.World arenas;

    public PlayerListener(Plugin plugin, DuelManager duels, Combat combat, Messages messages, Supplier<DuelsConfig> config,
            org.bukkit.World arenas) {
        this.plugin = plugin;
        this.duels = duels;
        this.combat = combat;
        this.messages = messages;
        this.config = config;
        this.arenas = arenas;
    }

    private void freeze(Player p, Cancellable e) {
        if (duels.still(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    // golpes

    private static Player attacker(EntityDamageByEntityEvent e) {
        Entity cause = e.getDamageSource().getCausingEntity();
        return cause instanceof Player p ? p : e.getDamager() instanceof Player p ? p : null;
    }

    /**
     * El fuego amigo de los clanes no vale entre los dos del duelo. Se deshace en LOW, que es donde lo cancelan: las
     * habilidades de otros plugins, que deciden despues, siguen valiendo.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void allowRivals(EntityDamageByEntityEvent e) {
        Player by = attacker(e);
        if (e.isCancelled() && by != null && duels.fighting(by.getUniqueId(), e.getEntity().getUniqueId())) {
            e.setCancelled(false);
        }
    }

    /** Nadie de fuera toca a uno del duelo, ni al reves. Y fuera de la pelea no hay dano. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Player by = e instanceof EntityDamageByEntityEvent b ? attacker(b) : null;
        if (e.getEntity() instanceof Player victim) {
            if (duels.still(victim.getUniqueId())) {
                e.setCancelled(true);
                return;
            }
            if (by != null && !by.equals(victim)
                    && (duels.inDuel(victim.getUniqueId()) || duels.inDuel(by.getUniqueId()))
                    && !duels.fighting(by.getUniqueId(), victim.getUniqueId())) {
                e.setCancelled(true);
            }
        } else if (by != null && duels.still(by.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    /**
     * El golpe mortal acaba el duelo y no mata a nadie. Se mira en MONITOR, y se cancela ahi a proposito: es cuando ya
     * han decidido los objetos que salvan de morir.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLastHit(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim)) {
            return;
        }
        if (duels.inDuel(victim.getUniqueId())) {
            if (e.getFinalDamage() >= victim.getHealth() && !saved(victim, e.getCause())) {
                e.setCancelled(true);
                duels.death(victim);
            }
            return;
        }
        Player by = e instanceof EntityDamageByEntityEvent b ? attacker(b) : null;
        if (by != null && !by.equals(victim)) {
            long now = DuelManager.now();
            combat.hit(victim, now);
            combat.hit(by, now);
        }
    }

    /** Si lleva un totem en la mano y ese dano lo admite. */
    private static boolean saved(Player p, EntityDamageEvent.DamageCause cause) {
        return cause != EntityDamageEvent.DamageCause.VOID && cause != EntityDamageEvent.DamageCause.KILL
                && (isTotem(p.getInventory().getItemInMainHand()) || isTotem(p.getInventory().getItemInOffHand()));
    }

    @SuppressWarnings("UnstableApiUsage")
    private static boolean isTotem(ItemStack i) {
        return !i.isEmpty() && i.hasData(io.papermc.paper.datacomponent.DataComponentTypes.DEATH_PROTECTION);
    }

    /** Por si algo mata sin golpe. Antes que nadie, para que ningun plugin cuente la muerte. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        if (duels.inOpenDuel(e.getPlayer().getUniqueId()) || duels.locked(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            duels.death(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        if (!(e.getPotion().getShooter() instanceof Player by)) {
            return;
        }
        for (LivingEntity hit : e.getAffectedEntities()) {
            if (hit instanceof Player p && !p.equals(by)
                    && (duels.inDuel(p.getUniqueId()) || duels.inDuel(by.getUniqueId()))
                    && !duels.fighting(by.getUniqueId(), p.getUniqueId())) {
                e.setIntensity(p, 0);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p) {
            freeze(p, e);
        }
    }

    // entrar y salir

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        duels.quit(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        duels.join(e.getPlayer());
    }

    // moverse

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e instanceof PlayerTeleportEvent || !e.hasChangedPosition()) {
            return;
        }
        Player p = e.getPlayer();
        Duel d = duels.active(p.getUniqueId());
        Location from = e.getFrom();
        Location to = e.getTo();
        if (duels.locked(p.getUniqueId()) || d != null && d.phase() == Duel.Phase.COUNTDOWN) {
            // Caer si puede: si no, el servidor lo echaria por volar.
            Location stay = from.clone();
            stay.setYaw(to.getYaw());
            stay.setPitch(to.getPitch());
            stay.setY(Math.min(from.getY(), to.getY()));
            e.setTo(stay);
        } else if (d != null && !d.arena().contains(to) && !d.arena().box().below(to.getY())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (duels.isMoving(p.getUniqueId())) {
            return;
        }
        Location to = e.getTo();
        Duel d = duels.active(p.getUniqueId());
        if (duels.still(p.getUniqueId())) {
            e.setCancelled(true);
        } else if (d != null) {
            if (!to.getWorld().equals(arenas) || !d.arena().contains(to)) {
                e.setCancelled(true);
            }
        } else if (to.getWorld().equals(arenas) && !p.hasPermission(DuelManager.ARENA_PERMISSION)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        if (duels.inDuel(e.getPlayer().getUniqueId()) || duels.locked(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (duels.inDuel(id) && !duels.isRestoring(id) && e.getNewGameMode() != org.bukkit.GameMode.SURVIVAL) {
            e.setCancelled(true);
        }
    }

    // comandos

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!duels.inDuel(p.getUniqueId()) && !duels.locked(p.getUniqueId())) {
            return;
        }
        String[] words = e.getMessage().substring(1).toLowerCase(Locale.ROOT).split("\\s+");
        String label = words[0].contains(":") ? words[0].substring(words[0].indexOf(':') + 1) : words[0];
        boolean ours = label.equals("duel") || label.equals("duelo");
        if (ours || config.get().commands().contains(label)) {
            return;
        }
        e.setCancelled(true);
        messages.send(p, "fight.no-commands", Map.of());
    }

    // objetos

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (duels.still(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        // Llenar un frasco da un objeto nuevo, sin la marca del kit.
        if (duels.inDuel(p.getUniqueId()) && e.getItem() != null && e.getItem().getType() == Material.GLASS_BOTTLE) {
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        // A la decoracion y a las criaturas se les pueden dar objetos, que se perderian.
        if (duels.still(e.getPlayer().getUniqueId())
                || duels.inDuel(e.getPlayer().getUniqueId()) && !(e.getRightClicked() instanceof Player)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onArmorStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
        if (duels.inOpenDuel(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!duels.canSort(e.getWhoClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!duels.canSort(e.getWhoClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if ((duels.inDuel(e.getPlayer().getUniqueId()) || duels.locked(e.getPlayer().getUniqueId()))
                && !(e.getInventory().getHolder(false) instanceof Menu)) {
            e.setCancelled(true);
            // Hay plugins (NookureStaff) que apuntan el menu como abierto antes de abrirlo y solo lo olvidan al
            // cerrarse: sin este aviso le cancelarian todos los clics para siempre.
            Bukkit.getScheduler().runTask(plugin, () -> new InventoryCloseEvent(e.getView(),
                    InventoryCloseEvent.Reason.CANT_USE).callEvent());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (duels.inDuel(e.getWhoClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        freeze(e.getPlayer(), e);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (!duels.canSort(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) {
            freeze(p, e);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent e) {
        freeze(e.getPlayer(), e);
    }

    /** El frasco o el cuenco vacio de algo del kit tambien es del kit. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAte(PlayerItemConsumeEvent e) {
        if (!duels.inDuel(e.getPlayer().getUniqueId()) || duels.kitMark().get(e.getItem()).isEmpty()) {
            return;
        }
        ItemStack left = e.getReplacement();
        if (left == null) {
            Material m = switch (e.getItem().getType()) {
                case POTION, HONEY_BOTTLE -> Material.GLASS_BOTTLE;
                case MILK_BUCKET -> Material.BUCKET;
                case MUSHROOM_STEW, RABBIT_STEW, BEETROOT_SOUP, SUSPICIOUS_STEW -> Material.BOWL;
                default -> null;
            };
            left = m == null ? null : new ItemStack(m);
        }
        if (left != null && !left.isEmpty()) {
            duels.kitMark().set(left, 1);
            e.setReplacement(left);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (e.getEntity() instanceof Player p) {
            freeze(p, e);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (e.getEntity().getShooter() instanceof Player p) {
            freeze(p, e);
        }
    }

    /** Marca lo que sale de vaciar o llenar un cubo del kit. */
    ItemStack sameOrigin(ItemStack result, Player p, EquipmentSlot hand) {
        if (result != null && !result.isEmpty()
                && duels.kitMark().get(p.getInventory().getItem(hand)).isPresent()) {
            duels.kitMark().set(result, 1);
        }
        return result;
    }
}
