package net.aristia.smallblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundGroup;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

/** Players placing and breaking pieces, and the outline showing where the next one goes. */
final class Building {
    /** One click can arrive as several events. Holding the button down repeats every 4 ticks. */
    private static final int SAME_CLICK_TICKS = 2;

    private record Preview(BlockDisplay display, Aim.Spot spot, Items.Held held) {
    }

    private final SmallBlocks plugin;
    private final Pieces pieces;
    private final Items items;
    private final Map<UUID, Integer> lastPlace = new HashMap<>();
    private final Map<UUID, Integer> lastBreak = new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    /** Set while asking other plugins, so this one ignores its own questions. */
    private boolean asking;

    Building(SmallBlocks plugin, Pieces pieces, Items items) {
        this.plugin = plugin;
        this.pieces = pieces;
        this.items = items;
    }

    boolean isAsking() {
        return asking;
    }

    void place(Player player, Items.Held held) {
        if (repeated(lastPlace, player)) {
            return;
        }
        Aim aim = Aim.of(player, pieces);
        Aim.Spot spot = aim == null ? null : aim.spot(held.shape(), pieces);
        if (spot == null || !mayBuild(player, spot.block())) {
            return;
        }
        Block block = spot.block();
        if (held.shape().solid && someoneIn(spot)) {
            return;
        }
        if (pieces.count(block) >= plugin.settings().maxPieces()) {
            player.sendActionBar(Component.text("This chunk has as many small blocks as it can hold"));
            return;
        }
        if (held.shape().solid) {
            Cell cell = pieces.at(block);
            List<Box> solid = new ArrayList<>(cell == null ? List.of() : cell.solidBoxes());
            solid.add(spot.box());
            if (pieces.cubesWith(block, solid) > plugin.settings().maxCubes()) {
                player.sendActionBar(Component.text("This chunk has as many solid small blocks as it can hold"));
                return;
            }
        }
        ItemStack inHand = player.getInventory().getItemInMainHand();
        Block against = aim.block() != null ? aim.block() : block;
        BlockPlaceEvent event = new BlockPlaceEvent(block, block.getState(), against, inHand, player, true,
            EquipmentSlot.HAND);
        ask(event);
        // Another plugin may have changed what's in the hand.
        if (event.isCancelled() || !event.canBuild()
            || !held.equals(items.read(player.getInventory().getItemInMainHand()))) {
            return;
        }
        pieces.place(block, held.shape(), held.material(), spot.box());
        if (player.getGameMode() != GameMode.CREATIVE) {
            player.getInventory().getItemInMainHand().subtract();
        }
        player.swingMainHand();
        SoundGroup sound = held.material().createBlockData().getSoundGroup();
        block.getWorld().playSound(middle(spot), sound.getPlaceSound(), (sound.getVolume() + 1) / 2,
            sound.getPitch() * 0.8f);
    }

    /** Breaks the piece the player is looking at. False if they aren't looking at one. */
    boolean breakPiece(Player player) {
        Aim aim = Aim.of(player, pieces);
        if (aim == null || aim.piece() == null) {
            // The rest of a click that just broke one mustn't start on the block behind it.
            Integer last = lastBreak.get(player.getUniqueId());
            return last != null && Bukkit.getCurrentTick() - last <= SAME_CLICK_TICKS;
        }
        if (repeated(lastBreak, player)) {
            return true;
        }
        Block block = aim.cell().block();
        if (!mayBuild(player, block)) {
            return true;
        }
        BlockBreakEvent event = new BlockBreakEvent(block, player);
        event.setExpToDrop(0);
        ask(event);
        if (event.isCancelled()) {
            return true;
        }
        Piece piece = aim.piece();
        pieces.remove(aim.cell(), piece);
        Location at = middle(new Aim.Spot(block, piece.box()));
        if (player.getGameMode() != GameMode.CREATIVE) {
            block.getWorld().dropItem(at, items.create(piece.shape(), piece.material(), 1));
        }
        BlockData data = piece.material().createBlockData();
        SoundGroup sound = data.getSoundGroup();
        block.getWorld().playSound(at, sound.getBreakSound(), (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
        block.getWorld().spawnParticle(Particle.BLOCK, at, 12, 0.1, 0.1, 0.1, data);
        return true;
    }

    private void ask(org.bukkit.event.Event event) {
        asking = true;
        try {
            Bukkit.getPluginManager().callEvent(event);
        } finally {
            asking = false;
        }
    }

    private static boolean repeated(Map<UUID, Integer> last, Player player) {
        int now = Bukkit.getCurrentTick();
        Integer before = last.get(player.getUniqueId());
        if (before != null && now - before <= SAME_CLICK_TICKS) {
            return true;
        }
        last.put(player.getUniqueId(), now);
        return false;
    }

    private static boolean mayBuild(Player player, Block block) {
        if (!player.hasPermission("smallblocks.use") || player.getGameMode() == GameMode.ADVENTURE
            || player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        // Clicks on pieces skip the game's own spawn protection, so check it here.
        int radius = Bukkit.getSpawnRadius();
        if (radius <= 0 || player.isOp() || !block.getWorld().equals(Bukkit.getWorlds().getFirst())
            || Bukkit.getOperators().isEmpty()) {
            return true;
        }
        Location spawn = block.getWorld().getSpawnLocation();
        return Math.max(Math.abs(block.getX() - spawn.getBlockX()), Math.abs(block.getZ() - spawn.getBlockZ())) > radius;
    }

    private boolean someoneIn(Aim.Spot spot) {
        Box b = spot.box();
        double u = Box.UNITS;
        BoundingBox space = new BoundingBox(b.x1() / u, b.y1() / u, b.z1() / u, b.x2() / u, b.y2() / u, b.z2() / u)
            .shift(spot.block().getLocation()).expand(-0.01);
        return !spot.block().getWorld().getNearbyEntities(space, e -> e instanceof LivingEntity && !pieces.isCube(e)
            && !(e instanceof Player p && p.getGameMode() == GameMode.SPECTATOR)).isEmpty();
    }

    private static Location middle(Aim.Spot spot) {
        Box b = spot.box();
        double u = 2.0 * Box.UNITS;
        return spot.block().getLocation().add((b.x1() + b.x2()) / u, (b.y1() + b.y2()) / u, (b.z1() + b.z2()) / u);
    }

    /** Runs every other tick. */
    void updatePreviews() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Items.Held held = items.read(player.getInventory().getItemInMainHand());
            Aim aim = held == null || player.getGameMode() == GameMode.SPECTATOR ? null : Aim.of(player, pieces);
            Aim.Spot spot = aim == null ? null : aim.spot(held.shape(), pieces);
            Preview now = previews.get(player.getUniqueId());
            if (now != null && spot != null && spot.equals(now.spot) && held.equals(now.held) && now.display.isValid()) {
                continue;
            }
            hidePreview(player);
            if (spot == null) {
                continue;
            }
            BlockDisplay display = player.getWorld().spawn(Pieces.centre(spot.block()), BlockDisplay.class, d -> {
                pieces.show(d, held.material(), spot.box(), -0.005f);
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setGlowing(true);
            });
            player.showEntity(plugin, display);
            previews.put(player.getUniqueId(), new Preview(display, spot, held));
        }
    }

    void hidePreview(Player player) {
        Preview preview = previews.remove(player.getUniqueId());
        if (preview != null) {
            preview.display.remove();
        }
    }

    void left(Player player) {
        hidePreview(player);
        lastPlace.remove(player.getUniqueId());
        lastBreak.remove(player.getUniqueId());
    }

    void close() {
        previews.values().forEach(p -> p.display.remove());
        previews.clear();
    }
}
