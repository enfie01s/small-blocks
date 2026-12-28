package net.aristia.smallblocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Every piece in the loaded chunks. A piece is saved in the world as a block display with its details on it.
 * What makes it solid is never saved: invisible shulkers shrunk to cubes, made only while a player is near.
 */
final class Pieces {
    /** Just under full size, so a cube never ties with the face of the block it sticks into. */
    private static final double SHRINK = 0.002;
    /** Cubes stay a little longer than needed, so walking back and forth doesn't keep remaking them. */
    private static final double KEEP_EXTRA = 2;
    private static final int CUBES_PER_PASS = 80;
    /** Each cube costs the server a few microseconds a tick, so this bounds what any build can cost. */
    private static final int CUBES_PER_PLAYER = 300;
    private static final int PASSES_AHEAD = 3;
    /** Moving further than this between passes is a teleport, not a direction. */
    private static final double TELEPORT = 12;
    private static final int CHECKS_PER_PASS = 100;
    private static final BlockFace[] SIDES = {
        BlockFace.WEST, BlockFace.EAST, BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH};

    private final SmallBlocks plugin;
    private final NamespacedKey pieceKey;
    private final NamespacedKey cubeKey;
    private final Map<UUID, Map<Long, Map<Long, Cell>>> worlds = new HashMap<>();
    private final Set<Cell> active = new HashSet<>();
    private final ArrayDeque<Cell> toCheck = new ArrayDeque<>();
    private final List<BlockDisplay> added = new ArrayList<>();
    private Map<UUID, Location> lastSeen = Map.of();
    private boolean warned;
    /** Where each cube in the world is, for Geyser's threads, which can't look at entities. */
    private final Map<UUID, Vector> cubePlaces = new ConcurrentHashMap<>();
    private int changes;

    Pieces(SmallBlocks plugin) {
        this.plugin = plugin;
        pieceKey = new NamespacedKey(plugin, "piece");
        cubeKey = new NamespacedKey(plugin, "cube");
    }

    // Finding

    Cell at(Block block) {
        Map<Long, Cell> chunk = chunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
        return chunk.get(block.getBlockKey());
    }

    private Map<Long, Cell> chunk(World world, int cx, int cz) {
        return worlds.getOrDefault(world.getUID(), Map.of()).getOrDefault(Chunk.getChunkKey(cx, cz), Map.of());
    }

    private Collection<Cell> all() {
        List<Cell> cells = new ArrayList<>();
        worlds.values().forEach(chunks -> chunks.values().forEach(chunk -> cells.addAll(chunk.values())));
        return cells;
    }

    boolean isCube(Entity entity) {
        return entity instanceof Shulker && entity.getPersistentDataContainer().has(cubeKey);
    }

    /** Where a cube is, or null if this isn't one. */
    Vector cubePlace(UUID entity) {
        return cubePlaces.get(entity);
    }

    /** Goes up whenever a piece comes or goes. */
    int changes() {
        return changes;
    }

    /** The pieces nearest a place, closest first. */
    List<Piece> nearest(Location at, double distance, int most) {
        if (most <= 0) {
            return List.of();
        }
        List<Map.Entry<Double, Piece>> found = new ArrayList<>();
        int chunks = (int) Math.ceil(distance / 16);
        for (int cx = -chunks; cx <= chunks; cx++) {
            for (int cz = -chunks; cz <= chunks; cz++) {
                for (Cell cell : chunk(at.getWorld(), (at.getBlockX() >> 4) + cx, (at.getBlockZ() >> 4) + cz).values()) {
                    double away = cell.distanceSquared(at.getX(), at.getY(), at.getZ());
                    if (away <= distance * distance) {
                        cell.pieces.forEach(piece -> found.add(Map.entry(away, piece)));
                    }
                }
            }
        }
        found.sort(Map.Entry.comparingByKey());
        return found.stream().limit(most).map(Map.Entry::getValue).toList();
    }

    int count(Block block) {
        return chunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4).values().stream()
            .mapToInt(c -> c.pieces.size()).sum();
    }

    /** Solid cubes the chunk would need with these solid boxes in the block's space. */
    int cubesWith(Block block, List<Box> solid) {
        int others = chunk(block.getWorld(), block.getX() >> 4, block.getZ() >> 4).values().stream()
            .filter(c -> c.x != block.getX() || c.y != block.getY() || c.z != block.getZ())
            .mapToInt(c -> c.cubes.size()).sum();
        return others + Mesher.mesh(solid, fullSides(block)).size();
    }

    // Changing

    Piece place(Block block, Shape shape, Material material, Box box) {
        BlockDisplay display = block.getWorld().spawn(centre(block), BlockDisplay.class, d -> {
            show(d, material, box, 0);
            save(d, shape, material, box);
        });
        Piece piece = new Piece(shape, material, box, display);
        Cell cell = add(block, piece);
        update(cell);
        return piece;
    }

    private void save(BlockDisplay display, Shape shape, Material material, Box box) {
        display.getPersistentDataContainer().set(pieceKey, PersistentDataType.STRING,
            shape.id() + ";" + material.name() + ";" + box.encode());
    }

    void remove(Cell cell, Piece piece) {
        if (cell.pieces.remove(piece)) {
            piece.display().remove();
            update(cell);
        }
    }

    static Location centre(Block block) {
        return new Location(block.getWorld(), block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
    }

    /** Points a display at the centre of a block space at a box in that space, grown by {@code grow} blocks. */
    void show(BlockDisplay display, Material material, Box box, float grow) {
        display.setBlock(material.createBlockData());
        display.setViewRange((float) (plugin.settings().viewDistance() / 64.0));
        float u = Box.UNITS;
        display.setTransformation(new Transformation(
            new Vector3f(box.x1() / u - 0.5f - grow, box.y1() / u - 0.5f - grow, box.z1() / u - 0.5f - grow),
            new Quaternionf(),
            new Vector3f((box.x2() - box.x1()) / u + 2 * grow, (box.y2() - box.y1()) / u + 2 * grow,
                (box.z2() - box.z1()) / u + 2 * grow),
            new Quaternionf()));
    }

    private Cell add(Block block, Piece piece) {
        Cell cell = worlds.computeIfAbsent(block.getWorld().getUID(), k -> new HashMap<>())
            .computeIfAbsent(Chunk.getChunkKey(block.getX() >> 4, block.getZ() >> 4), k -> new HashMap<>())
            .computeIfAbsent(block.getBlockKey(), k -> new Cell(block));
        cell.pieces.add(piece);
        changes++;
        return cell;
    }

    /** Works out a space's cubes again after its pieces or neighbours changed. */
    private void update(Cell cell) {
        changes++;
        if (cell.pieces.isEmpty()) {
            forget(cell);
            return;
        }
        cell.full = fullSides(cell.block());
        cell.refused = false;
        cell.cubes = Mesher.mesh(cell.boxes(), cell.full);
        if (cell.active) {
            spawnCubes(cell);
        }
    }

    private void forget(Cell cell) {
        changes++;
        removeCubes(cell);
        Map<Long, Map<Long, Cell>> chunks = worlds.get(cell.world.getUID());
        if (chunks == null) {
            return;
        }
        long key = Chunk.getChunkKey(cell.x >> 4, cell.z >> 4);
        Map<Long, Cell> chunk = chunks.get(key);
        if (chunk != null) {
            chunk.remove(Block.getBlockKey(cell.x, cell.y, cell.z));
            if (chunk.isEmpty()) {
                chunks.remove(key);
            }
        }
    }

    /** Only looks inside the block's own chunk: a cube in the next chunk would unload separately. */
    private static boolean[] fullSides(Block block) {
        boolean[] full = new boolean[SIDES.length];
        for (int i = 0; i < SIDES.length; i++) {
            Block next = block.getRelative(SIDES[i]);
            full[i] = next.getX() >> 4 == block.getX() >> 4 && next.getZ() >> 4 == block.getZ() >> 4
                && next.getType().isOccluding();
        }
        return full;
    }

    // Loading and saving

    void load(Collection<? extends Entity> entities) {
        load(entities, false);
    }

    /** An entity appeared: a piece, if WorldEdit pasted it or undid removing it. */
    void addedByOthers(Entity entity) {
        if (entity instanceof BlockDisplay display && display.getPersistentDataContainer().has(pieceKey)) {
            added.add(display);
        }
    }

    /** Takes in pieces that appeared since last time. Those placed or loaded as usual are already known. */
    void loadAdded() {
        if (!added.isEmpty()) {
            List<BlockDisplay> now = added.stream().filter(Entity::isValid).toList();
            added.clear();
            load(now, true);
        }
    }

    /** @param pasted whether these may land on pieces already there, which then stay instead */
    private void load(Collection<? extends Entity> entities, boolean pasted) {
        Set<Cell> changed = new HashSet<>();
        for (Entity entity : entities) {
            if (!(entity instanceof BlockDisplay display)) {
                continue;
            }
            String saved = display.getPersistentDataContainer().get(pieceKey, PersistentDataType.STRING);
            if (saved == null) {
                continue;
            }
            Block block = display.getLocation().getBlock();
            Cell known = at(block);
            if (known != null && known.pieces.stream().anyMatch(p -> p.display().equals(display))) {
                continue;
            }
            try {
                String[] parts = saved.split(";");
                Material material = Material.matchMaterial(parts[1]);
                if (material == null) {
                    throw new IllegalArgumentException("Unknown block " + parts[1]);
                }
                Shape shape = Shape.byId(parts[0]);
                Box box = Box.decode(parts[2]);
                if (display.getYaw() != 0 || display.getPitch() != 0) {
                    // Pasted by WorldEdit after a rotate, which turns the display but not the box saved on it.
                    box = box.turned(Math.round(display.getYaw() / 90));
                    display.setRotation(0, 0);
                    show(display, material, box, 0);
                    save(display, shape, material, box);
                }
                if (pasted && known != null && known.boxes().stream().anyMatch(box::overlaps)) {
                    display.remove();
                    continue;
                }
                display.setViewRange((float) (plugin.settings().viewDistance() / 64.0));
                changed.add(add(block, new Piece(shape, material, box, display)));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Ignored a piece at " + block.getX() + " " + block.getY() + " "
                    + block.getZ() + ": " + e.getMessage());
            }
        }
        changed.forEach(this::update);
    }

    void unload(World world, int cx, int cz) {
        List.copyOf(chunk(world, cx, cz).values()).forEach(this::forget);
    }

    void unload(World world) {
        all().stream().filter(c -> c.world.equals(world)).toList().forEach(this::forget);
    }

    void close() {
        List.copyOf(active).forEach(this::removeCubes);
        worlds.clear();
    }

    /** Something other than this plugin removed an entity (a command, say). */
    void removedByOthers(Entity entity) {
        cubePlaces.remove(entity.getUniqueId());
        if (entity instanceof BlockDisplay && entity.getPersistentDataContainer().has(pieceKey)) {
            Cell cell = at(entity.getLocation().getBlock());
            if (cell != null && cell.pieces.removeIf(p -> p.display().equals(entity))) {
                update(cell);
            }
        }
    }

    // Making pieces solid near players

    /** Runs every other tick. */
    void solidifyNearPlayers() {
        double near = plugin.settings().solidDistance();
        double far = near + KEEP_EXTRA;
        Set<Cell> keep = new HashSet<>();
        Map<Cell, Double> wanted = new HashMap<>();
        Map<UUID, Location> now = new HashMap<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            Location at = player.getLocation().add(0, player.getHeight() / 2, 0);
            now.put(player.getUniqueId(), at);
            Map<Cell, Double> close = near(at, ahead(lastSeen.get(player.getUniqueId()), at), far);
            List<Cell> order = new ArrayList<>(close.keySet());
            order.sort(Comparator.comparingDouble(close::get));
            int cubes = 0;
            for (Cell cell : order) {
                double d = close.get(cell);
                if (cell.refused || cell.cubes.isEmpty() || d > near * near && !cell.active) {
                    continue;
                }
                cubes += cell.cubes.size();
                if (cubes > CUBES_PER_PLAYER) {
                    break;
                }
                keep.add(cell);
                if (!cell.active || broken(cell)) {
                    wanted.merge(cell, d, Math::min);
                }
            }
        }
        lastSeen = now;
        for (Cell cell : List.copyOf(active)) {
            if (!keep.contains(cell)) {
                removeCubes(cell);
            }
        }
        // Closest first, a limited number at a time, so arriving at a big build doesn't stall the server.
        int spawned = 0;
        List<Cell> order = new ArrayList<>(wanted.keySet());
        order.sort(Comparator.comparingDouble(wanted::get));
        for (Cell cell : order) {
            if (spawned >= CUBES_PER_PASS) {
                break;
            }
            spawned += spawnCubes(cell);
        }
    }

    /** Where a player will be shortly if they keep going, so what they're falling or flying towards is ready. */
    private static Location ahead(Location before, Location at) {
        if (before == null || before.getWorld() != at.getWorld() || before.distanceSquared(at) > TELEPORT * TELEPORT) {
            return at;
        }
        return at.clone().add(at.clone().subtract(before).multiply(PASSES_AHEAD));
    }

    /** The spaces within a distance of the line between two points, with their distance squared. */
    private Map<Cell, Double> near(Location from, Location to, double distance) {
        Map<Cell, Double> found = new HashMap<>();
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double length = dx * dx + dy * dy + dz * dz;
        int x1 = (int) Math.floor(Math.min(from.getX(), to.getX()) - distance) >> 4;
        int x2 = (int) Math.floor(Math.max(from.getX(), to.getX()) + distance) >> 4;
        int z1 = (int) Math.floor(Math.min(from.getZ(), to.getZ()) - distance) >> 4;
        int z2 = (int) Math.floor(Math.max(from.getZ(), to.getZ()) + distance) >> 4;
        for (int cx = x1; cx <= x2; cx++) {
            for (int cz = z1; cz <= z2; cz++) {
                for (Cell cell : chunk(from.getWorld(), cx, cz).values()) {
                    double along = length == 0 ? 0 : Math.clamp(((cell.x + 0.5 - from.getX()) * dx
                        + (cell.y + 0.5 - from.getY()) * dy + (cell.z + 0.5 - from.getZ()) * dz) / length, 0, 1);
                    double d = cell.distanceSquared(from.getX() + dx * along, from.getY() + dy * along,
                        from.getZ() + dz * along);
                    if (d <= distance * distance) {
                        found.put(cell, d);
                    }
                }
            }
        }
        return found;
    }

    /** A cube was removed by something else, such as /kill. */
    private static boolean broken(Cell cell) {
        for (ItemDisplay seat : cell.seats.values()) {
            if (!whole(seat)) {
                return true;
            }
        }
        return false;
    }

    private static boolean whole(ItemDisplay seat) {
        return seat.isValid() && !seat.isEmpty() && !seat.getPassengers().getFirst().isDead();
    }

    private int spawnCubes(Cell cell) {
        cell.active = true;
        active.add(cell);
        Set<Mesher.Cube> wanted = new HashSet<>(cell.cubes);
        cell.seats.entrySet().removeIf(e -> {
            if (wanted.contains(e.getKey()) && whole(e.getValue())) {
                return false;
            }
            removeCube(e.getValue());
            return true;
        });
        int spawned = 0;
        for (Mesher.Cube cube : cell.cubes) {
            if (!cell.seats.containsKey(cube)) {
                ItemDisplay seat = spawnCube(cell, cube);
                spawned++;
                if (!whole(seat)) {
                    removeCube(seat);
                    refused(cell);
                    break;
                }
                cell.seats.put(cube, seat);
            }
        }
        return spawned;
    }

    private void refused(Cell cell) {
        removeCubes(cell);
        cell.refused = true;
        if (!warned) {
            warned = true;
            plugin.getLogger().warning("Another plugin stops pieces being solid at " + cell.world.getName() + " "
                + cell.x + " " + cell.y + " " + cell.z + " (it removes the shulkers). Other places aren't logged.");
        }
    }

    /** A shulker off the block grid snaps back to it unless it's sitting on something. */
    private ItemDisplay spawnCube(Cell cell, Mesher.Cube cube) {
        double size = cube.size() / (double) Box.UNITS;
        Location at = new Location(cell.world,
            cell.x + cube.x() / (double) Box.UNITS + size / 2,
            cell.y + cube.y() / (double) Box.UNITS + SHRINK / 2,
            cell.z + cube.z() / (double) Box.UNITS + size / 2);
        ItemDisplay seat = cell.world.spawn(at, ItemDisplay.class, e -> e.setPersistent(false));
        Shulker shulker = cell.world.spawn(at, Shulker.class, s -> {
            s.getAttribute(Attribute.SCALE).setBaseValue(size - SHRINK);
            s.setAI(false);
            s.setGravity(false);
            s.setInvisible(true);
            s.setInvulnerable(true);
            s.setSilent(true);
            s.setPersistent(false);
            s.setRemoveWhenFarAway(false); // also keeps it out of the monster limit
            s.getPersistentDataContainer().set(cubeKey, PersistentDataType.BOOLEAN, true);
            cubePlaces.put(s.getUniqueId(), at.toVector());
        });
        seat.addPassenger(shulker);
        return seat;
    }

    private void removeCubes(Cell cell) {
        cell.seats.values().forEach(this::removeCube);
        cell.seats.clear();
        cell.active = false;
        active.remove(cell);
    }

    private void removeCube(ItemDisplay seat) {
        for (Entity cube : seat.getPassengers()) {
            cubePlaces.remove(cube.getUniqueId());
            cube.remove();
        }
        seat.remove();
    }

    /** Notices blocks changed next to pieces, a few spaces at a time, whatever changed them. */
    void checkNeighbours() {
        if (toCheck.isEmpty()) {
            toCheck.addAll(all());
        }
        for (int i = 0; i < CHECKS_PER_PASS && !toCheck.isEmpty(); i++) {
            check(toCheck.poll());
        }
    }

    /** The same for the spaces around one block, straight away. */
    void checkAround(Block block) {
        for (BlockFace side : SIDES) {
            Block next = block.getRelative(side);
            Cell cell = at(next);
            if (cell != null) {
                check(cell);
            }
        }
    }

    private void check(Cell cell) {
        if (at(cell) && !Arrays.equals(cell.full, fullSides(cell.block()))) {
            update(cell);
        }
    }

    /** Whether the space is still loaded with pieces in it. */
    private boolean at(Cell cell) {
        return chunk(cell.world, cell.x >> 4, cell.z >> 4).get(Block.getBlockKey(cell.x, cell.y, cell.z)) == cell;
    }

    /** For the load test and the server owner: pieces, spaces and cubes in the world now. */
    String summary() {
        Collection<Cell> cells = all();
        return cells.stream().mapToInt(c -> c.pieces.size()).sum() + " pieces in " + cells.size() + " block spaces, "
            + active.stream().mapToInt(c -> c.seats.size()).sum() + " solid cubes near players";
    }
}
