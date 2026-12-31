package net.bowlmc.duels.listener;

import java.util.List;
import java.util.function.Supplier;
import net.bowlmc.duels.arena.Arena;
import net.bowlmc.duels.arena.Arenas;
import net.bowlmc.duels.config.DuelsConfig;
import net.bowlmc.duels.duel.Duel;
import net.bowlmc.duels.duel.DuelManager;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.event.world.StructureGrowEvent;

/** El mundo de las arenas: no cambia nada que no sea de un duelo, y lo de un duelo se queda dentro de su arena. */
public final class ArenaListener implements Listener {
    private final Arenas arenas;
    private final World world;
    private final DuelManager duels;
    private final PlayerListener players;
    private final Supplier<DuelsConfig> config;

    public ArenaListener(Arenas arenas, DuelManager duels, PlayerListener players, Supplier<DuelsConfig> config) {
        this.arenas = arenas;
        this.world = arenas.world();
        this.duels = duels;
        this.players = players;
        this.config = config;
    }

    private boolean here(Block b) {
        return b.getWorld().equals(world);
    }

    private boolean here(Entity e) {
        return e.getWorld().equals(world);
    }

    /** La arena de ese bloque si hay una pelea en ella, o null. */
    private Arena busy(Block b) {
        for (Arena a : arenas.all()) {
            if (a.state() == Arena.State.BUSY && a.contains(b)) {
                return a;
            }
        }
        return null;
    }

    private void deny(Block b, Cancellable e) {
        if (here(b)) {
            e.setCancelled(true);
        }
    }

    /** Un admin construyendo: tiene permiso y no esta en un duelo. */
    private boolean builder(Player p) {
        return !duels.inDuel(p.getUniqueId()) && p.hasPermission(DuelManager.ARENA_PERMISSION);
    }

    /** Si puede poner eso ahi. Lo que ponga se queda apuntado. */
    private boolean mayPlace(Player p, Block at, Material what) {
        Duel d = duels.active(p.getUniqueId());
        if (d == null || d.phase() != Duel.Phase.FIGHT || !d.arena().contains(at)) {
            return false;
        }
        DuelsConfig c = config.get();
        if (d.own() ? !c.ownPlace().contains(what) : !c.kitPlace()) {
            return false;
        }
        d.arena().placed(at);
        return true;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (here(e.getBlock()) && !builder(e.getPlayer())
                && !mayPlace(e.getPlayer(), e.getBlock(), e.getItemInHand().getType())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!here(e.getBlock()) || builder(e.getPlayer())) {
            return;
        }
        Duel d = duels.active(e.getPlayer().getUniqueId());
        if (d == null || d.phase() != Duel.Phase.FIGHT || !d.arena().isPlaced(e.getBlock())) {
            e.setCancelled(true);
        } else if (!d.own()) {
            e.setDropItems(false);
            e.setExpToDrop(0);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent e) {
        if (!here(e.getBlock()) || builder(e.getPlayer())) {
            return;
        }
        if (!mayPlace(e.getPlayer(), e.getBlock(), e.getBucket())) {
            e.setCancelled(true);
        } else {
            e.setItemStack(players.sameOrigin(e.getItemStack(), e.getPlayer(), e.getHand()));
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent e) {
        if (!here(e.getBlock()) || builder(e.getPlayer())) {
            return;
        }
        Duel d = duels.active(e.getPlayer().getUniqueId());
        if (d == null || d.phase() != Duel.Phase.FIGHT || !d.arena().isPlaced(e.getBlock())) {
            e.setCancelled(true);
        } else {
            e.setItemStack(players.sameOrigin(e.getItemStack(), e.getPlayer(), e.getHand()));
        }
    }

    /** Puertas, cofres, camas, macetas... de la arena no se usan. */
    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !here(b) || builder(e.getPlayer())) {
            return;
        }
        Duel d = duels.active(e.getPlayer().getUniqueId());
        if (d != null && d.arena().isPlaced(b)) {
            return;
        }
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK && b.getType().isInteractable()) {
            e.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    // explosiones: solo se llevan lo puesto en el duelo

    private void keepArena(List<Block> blocks) {
        blocks.removeIf(b -> {
            Arena a = busy(b);
            return a == null || !a.isPlaced(b);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (here(e.getEntity())) {
            keepArena(e.blockList());
            e.setYield(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent e) {
        if (here(e.getBlock())) {
            keepArena(e.blockList());
            e.setYield(0);
        }
    }

    // el agua y la lava corren dentro de la arena, sin llevarse la decoracion

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!here(e.getBlock())) {
            return;
        }
        Arena a = busy(e.getToBlock());
        Block to = e.getToBlock();
        if (a == null || !to.isEmpty() && !to.isLiquid() && !a.isPlaced(to)) {
            e.setCancelled(true);
        } else {
            a.placed(to);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        if (here(e.getBlock())) {
            Arena a = busy(e.getBlock());
            if (a == null || !a.isPlaced(e.getBlock())) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (!here(e.getBlock())) {
            return;
        }
        Arena a = busy(e.getBlock());
        if (a == null || e.getCause() == BlockIgniteEvent.IgniteCause.SPREAD
                || e.getCause() == BlockIgniteEvent.IgniteCause.LAVA) {
            e.setCancelled(true);
        } else {
            a.placed(e.getBlock());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (here(e.getBlock())) {
            Arena a = busy(e.getBlock());
            // Arena y grava puestas en el duelo pueden caer; el resto no se mueve.
            if (e.getEntityType() != EntityType.FALLING_BLOCK || a == null
                    || !e.getBlock().isEmpty() && !a.isPlaced(e.getBlock())) {
                e.setCancelled(true);
            } else {
                a.placed(e.getBlock());
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGrow(BlockGrowEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent e) {
        deny(e.getBlock(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTree(StructureGrowEvent e) {
        if (e.getWorld().equals(world)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PortalCreateEvent e) {
        if (e.getWorld().equals(world)) {
            e.setCancelled(true);
        }
    }

    // entidades

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (here(e.getEntity()) && e.getSpawnReason() == SpawnReason.NATURAL) {
            e.setCancelled(true);
        }
    }

    /** La arena de un duelo con kit en marcha en ese sitio, o null. */
    private Arena kitDuel(Block b) {
        Arena a = busy(b);
        if (a == null) {
            return null;
        }
        for (Player p : world.getPlayers()) {
            Duel d = duels.active(p.getUniqueId());
            if (d != null && d.arena() == a) {
                return d.own() ? null : a;
            }
        }
        return null;
    }

    /**
     * Lo que cae al suelo no se quema, no explota y no caduca: al acabar tiene dueno. Menos lo que suelta un bloque del
     * kit al romperse solo (por el agua, por quitar el de debajo), que no lleva la marca y pareceria de alguien.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItem(ItemSpawnEvent e) {
        if (here(e.getEntity())) {
            Block at = e.getLocation().getBlock();
            if (e.getEntity().getThrower() == null && !e.getEntity().getItemStack().hasItemMeta()) {
                Arena a = kitDuel(at);
                if (a != null && a.isPlaced(at)) {
                    e.setCancelled(true);
                    return;
                }
            }
            e.getEntity().setInvulnerable(true);
            e.getEntity().setUnlimitedLifetime(true);
        }
    }

    /** Arena, grava o un yunque del kit que caen donde no caben. */
    @EventHandler(ignoreCancelled = true)
    public void onFallingDrop(EntityDropItemEvent e) {
        if (here(e.getEntity()) && e.getEntityType() == EntityType.FALLING_BLOCK
                && kitDuel(e.getEntity().getLocation().getBlock()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryPickupItemEvent e) {
        if (here(e.getItem())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Player) && here(e.getEntity())) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecorationHit(EntityDamageEvent e) {
        if (here(e.getEntity()) && Arenas.isDecoration(e.getEntity())
                && !(e instanceof EntityDamageByEntityEvent b && b.getDamager() instanceof Player p && builder(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHanging(HangingBreakEvent e) {
        if (here(e.getEntity()) && !(e instanceof org.bukkit.event.hanging.HangingBreakByEntityEvent b
                && b.getRemover() instanceof Player p && builder(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHanging(HangingPlaceEvent e) {
        if (here(e.getEntity()) && (e.getPlayer() == null || !builder(e.getPlayer()))) {
            e.setCancelled(true);
        }
    }

    /** Barcos, soportes de armadura... no: se perderian. Los cristales si, como cualquier bloque. */
    @EventHandler(ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) {
        if (!here(e.getEntity()) || e.getPlayer() == null || builder(e.getPlayer())) {
            return;
        }
        Duel d = duels.active(e.getPlayer().getUniqueId());
        DuelsConfig c = config.get();
        boolean crystal = e.getEntityType() == EntityType.END_CRYSTAL && d != null
                && d.phase() == Duel.Phase.FIGHT && d.arena().contains(e.getEntity().getLocation())
                && (d.own() ? c.ownPlace().contains(Material.END_CRYSTAL) : c.kitPlace());
        if (!crystal) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBed(PlayerBedEnterEvent e) {
        deny(e.getBed(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (here(e.getPlayer()) && e.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            e.setCancelled(true);
        }
    }
}
