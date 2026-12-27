package net.aristia.smallblocks;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Passes game events on to {@link Building} and {@link Pieces}. */
final class Events implements Listener {
    private final SmallBlocks plugin;
    private final Pieces pieces;
    private final Items items;
    private final Building building;

    Events(SmallBlocks plugin, Pieces pieces, Items items, Building building) {
        this.plugin = plugin;
        this.pieces = pieces;
        this.items = items;
        this.building = building;
    }

    @EventHandler
    void onJoin(PlayerJoinEvent event) {
        items.removeShimmer(event.getPlayer().getInventory());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onOpen(InventoryOpenEvent event) {
        items.removeShimmer(event.getInventory());
    }

    // Clicks. A piece is clicked through its cube or, before that is there, through whatever is behind it.

    @SuppressWarnings("deprecation") // isInteractable is only a guess for some blocks, which is fine here
    @EventHandler(priority = EventPriority.LOW)
    void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Action action = event.getAction();
        if (action.isLeftClick()) {
            if (building.breakPiece(player)) {
                event.setCancelled(true);
            }
            return;
        }
        if (!action.isRightClick()) {
            return;
        }
        Items.Held held = items.read(event.getItem());
        if (held == null) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked != null && clicked.getType().isInteractable() && !player.isSneaking()) {
            Aim aim = Aim.of(player, pieces);
            if (aim == null || aim.piece() == null) {
                event.setUseItemInHand(Event.Result.DENY);
                return; // opens the chest, door or whatever it is
            }
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            building.place(player, held);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    void onAttack(PrePlayerAttackEntityEvent event) {
        if (pieces.isCube(event.getAttacked())) {
            event.setCancelled(true);
            building.breakPiece(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void onUseEntity(PlayerInteractEntityEvent event) {
        useCube(event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void onUseEntityAt(PlayerInteractAtEntityEvent event) {
        useCube(event);
    }

    private void useCube(PlayerInteractEntityEvent event) {
        if (!pieces.isCube(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        Items.Held held = items.read(event.getPlayer().getInventory().getItemInMainHand());
        if (held != null && event.getHand() == EquipmentSlot.HAND) {
            building.place(event.getPlayer(), held);
        }
    }

    /** Pieces aren't echo shards: keep them out of recipes. */
    @EventHandler
    void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (items.read(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    void onQuit(PlayerQuitEvent event) {
        building.left(event.getPlayer());
    }

    // The cubes aren't creatures.

    /** Claim flags and similar rules that keep monsters out would otherwise stop pieces being solid. */
    @EventHandler(priority = EventPriority.HIGHEST)
    void onSpawn(CreatureSpawnEvent event) {
        if (pieces.isCube(event.getEntity())) {
            event.setCancelled(false);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void onDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.KILL && pieces.isCube(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    void onDeath(EntityDeathEvent event) {
        if (pieces.isCube(event.getEntity())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler
    void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && pieces.isCube(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    // Keeping other things out of spaces with pieces in them.

    @EventHandler(ignoreCancelled = true)
    void onPlace(BlockPlaceEvent event) {
        if (building.isAsking()) {
            return;
        }
        boolean taken = pieces.at(event.getBlockPlaced()) != null;
        if (event instanceof BlockMultiPlaceEvent multi) {
            taken |= multi.getReplacedBlockStates().stream().anyMatch(s -> pieces.at(s.getBlock()) != null);
        }
        if (taken) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    void onBucket(PlayerBucketEmptyEvent event) {
        if (pieces.at(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    void onFlow(BlockFromToEvent event) {
        if (pieces.at(event.getToBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    void onPush(BlockPistonExtendEvent event) {
        BlockFace way = event.getDirection();
        if (pieces.at(event.getBlock().getRelative(way)) != null
            || event.getBlocks().stream().anyMatch(b -> pieces.at(b.getRelative(way)) != null)) {
            event.setCancelled(true);
        } else {
            checkSoon(event.getBlocks());
        }
    }

    // Blocks going away next to pieces. Anything missed here is noticed by the regular check.

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onPull(BlockPistonRetractEvent event) {
        checkSoon(event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onBreak(BlockBreakEvent event) {
        if (!building.isAsking()) {
            checkSoon(List.of(event.getBlock()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onExplode(EntityExplodeEvent event) {
        checkSoon(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onExplode(BlockExplodeEvent event) {
        checkSoon(event.blockList());
    }

    private void checkSoon(List<Block> blocks) {
        List<Block> changed = List.copyOf(blocks);
        Bukkit.getScheduler().runTask(plugin, () -> changed.forEach(pieces::checkAround));
    }

    // Loading

    @EventHandler
    void onLoad(EntitiesLoadEvent event) {
        pieces.load(event.getEntities());
    }

    @EventHandler
    void onAdd(EntityAddToWorldEvent event) {
        pieces.addedByOthers(event.getEntity());
    }

    @EventHandler
    void onUnload(EntitiesUnloadEvent event) {
        pieces.unload(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void onUnload(WorldUnloadEvent event) {
        pieces.unload(event.getWorld());
    }

    @EventHandler
    void onRemove(EntityRemoveEvent event) {
        if (event.getCause() != EntityRemoveEvent.Cause.UNLOAD) {
            pieces.removedByOthers(event.getEntity());
        }
    }
}
