package net.aristia.smallblocks;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.block.custom.NonVanillaCustomBlockData;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.geyser.api.block.custom.component.MaterialInstance;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.entity.property.type.GeyserBooleanEntityProperty;
import org.geysermc.geyser.api.entity.property.type.GeyserFloatEntityProperty;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomBlocksEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomItemsEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineResourcePacksEvent;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserBlockPlacer;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.geyser.api.predicate.item.ItemMatchPredicate;
import org.geysermc.geyser.api.util.CreativeCategory;
import org.geysermc.geyser.api.util.Identifier;

/**
 * Shows pieces to Bedrock players who join through Geyser. Bedrock has no block displays, so each piece near one of
 * them gets a helper that only they are sent: an empty text display, which Geyser is told to turn into the piece
 * from our Bedrock pack (made by pack/make-bedrock-pack.py). Only loaded when Geyser is there.
 */
final class Bedrock {
    /** What a piece looks like, by the numbers in the pack. Faces are up, down, north, south and the other sides. */
    private record Look(float width, float height, float depth, int[] textures, int[] frames, int material) {
        boolean oneTexture() {
            for (int texture : textures) {
                if (texture != textures[0]) {
                    return false;
                }
            }
            return true;
        }
    }

    /** What one player was last shown, and what that was worked out from. */
    private record View(Location at, int changes, Set<Piece> pieces) {
    }

    private static final Identifier PIECE = Identifier.of("smallblocks:piece");
    private static final String[] FACES = {"up", "down", "north", "south", "sides"};
    private static final int MOST_FRAMES = 64;
    private static final String[] RENDER_METHODS = {"opaque", "alpha_test", "blend"};

    private final SmallBlocks plugin;
    private final Pieces pieces;
    private final Items items;
    private final CustomEntityDefinition piece = CustomEntityDefinition.of(PIECE);
    private final CustomEntityDefinition solid = CustomEntityDefinition.of("smallblocks:solid");
    private final Map<Material, int[][]> faces = new HashMap<>();
    private final Map<Piece, TextDisplay> helpers = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();
    /** Read by Geyser's own threads. */
    private final Map<UUID, Look> looks = new ConcurrentHashMap<>();
    private int mostTextures;
    private volatile boolean ready;
    private volatile boolean warned;

    private GeyserFloatEntityProperty width;
    private GeyserFloatEntityProperty height;
    private GeyserFloatEntityProperty depth;
    private GeyserIntEntityProperty material;
    private GeyserBooleanEntityProperty oneTexture;
    private final GeyserIntEntityProperty[] textures = new GeyserIntEntityProperty[FACES.length];
    private final GeyserIntEntityProperty[] frames = new GeyserIntEntityProperty[FACES.length];

    Bedrock(SmallBlocks plugin, Pieces pieces, Items items) throws IOException {
        this.plugin = plugin;
        this.pieces = pieces;
        this.items = items;
        readBlocks();
        Path pack = plugin.getDataFolder().toPath().resolve("bedrock.mcpack");
        try (InputStream in = plugin.getResource("bedrock.mcpack")) {
            Files.copy(in, pack, StandardCopyOption.REPLACE_EXISTING);
        }
        var events = GeyserApi.api().eventBus();
        EventRegistrar us = EventRegistrar.of(plugin);
        events.subscribe(us, GeyserDefineEntitiesEvent.class, e -> {
            e.register(piece);
            e.register(solid);
        });
        events.subscribe(us, GeyserDefineEntityPropertiesEvent.class, this::defineProperties);
        events.subscribe(us, GeyserDefineCustomBlocksEvent.class, this::defineModels);
        events.subscribe(us, GeyserDefineCustomItemsEvent.class, this::defineItems);
        events.subscribe(us, GeyserDefineResourcePacksEvent.class,
            e -> e.register(ResourcePack.create(PackCodec.path(pack)), PriorityOption.HIGH));
        events.subscribe(us, ServerSpawnEntityEvent.class, this::onSpawn);
    }

    private void readBlocks() throws IOException {
        Properties saved = new Properties();
        try (InputStream in = plugin.getResource("bedrock-blocks.properties")) {
            saved.load(in);
        }
        for (String name : saved.stringPropertyNames()) {
            Material block = Material.matchMaterial(name);
            if (block == null) {
                continue;
            }
            String[] parts = saved.getProperty(name).split(",");
            int[][] numbers = new int[3][FACES.length];
            for (int i = 0; i < FACES.length; i++) {
                String[] face = parts[i].split("/");
                numbers[0][i] = Integer.parseInt(face[0]);
                numbers[1][i] = Integer.parseInt(face[1]);
                mostTextures = Math.max(mostTextures, numbers[0][i]);
            }
            numbers[2][0] = Integer.parseInt(parts[FACES.length]);
            faces.put(block, numbers);
        }
    }

    /** Goes through every piece the pack has pictures for. */
    private void eachPiece(BiConsumer<Shape, Material> use) {
        for (Material block : items.blocks()) {
            if (faces.containsKey(block)) {
                for (Shape shape : Shape.values()) {
                    use.accept(shape, block);
                }
            }
        }
    }

    /**
     * A block for every piece, only there so items can use it as their 3D picture. They're never in the world: placing
     * one puts down air on the player's side until the server shows the real piece.
     */
    private void defineModels(GeyserDefineCustomBlocksEvent event) {
        eachPiece((shape, block) -> {
            int[][] numbers = faces.get(block);
            boolean glass = block.name().endsWith("GLASS");
            CustomBlockComponents.Builder parts = CustomBlockComponents.builder()
                .geometry(GeometryComponent.builder()
                    .identifier("geometry.smallblocks." + (glass ? "glass_" : "item_") + shape.id()).build())
                .materialInstance("*", instance(numbers, FACES.length - 1))
                .placeAir(true);
            for (int i = 0; i < FACES.length - 1; i++) {
                if (numbers[0][i] != numbers[0][FACES.length - 1]) {
                    parts.materialInstance(FACES[i], instance(numbers, i));
                }
            }
            event.register(NonVanillaCustomBlockData.builder().namespace("smallblocks")
                .name(Items.label(shape, block) + "_model").includedInCreativeInventory(false)
                .components(parts.build()).build());
        });
    }

    private static MaterialInstance instance(int[][] numbers, int face) {
        return MaterialInstance.builder().texture("smallblocks_" + numbers[0][face])
            .renderMethod(RENDER_METHODS[numbers[2][0]]).faceDimming(true).build();
    }

    private void defineItems(GeyserDefineCustomItemsEvent event) {
        Identifier base = Identifier.of(Items.BASE.getKey().toString());
        eachPiece((shape, block) -> {
            String label = Items.label(shape, block);
            event.register(base, new Pictured(
                CustomItemDefinition.builder(id(label), Identifier.of(Items.model(shape, block).toString()))
                    .predicate(ItemMatchPredicate.customModelData(0, label))
                    .bedrockOptions(CustomItemBedrockOptions.builder().creativeCategory(CreativeCategory.NONE))
                    .build(),
                GeyserBlockPlacer.of(id(label + "_model"), true)));
        });
    }

    private static Identifier id(String name) {
        return Identifier.of("smallblocks", name);
    }

    private void defineProperties(GeyserDefineEntityPropertiesEvent event) {
        width = event.registerFloatProperty(PIECE, id("width"), 0, 1, 1f);
        height = event.registerFloatProperty(PIECE, id("height"), 0, 1, 1f);
        depth = event.registerFloatProperty(PIECE, id("depth"), 0, 1, 1f);
        material = event.registerIntegerProperty(PIECE, id("material"), 0, 2, 0);
        oneTexture = event.registerBooleanProperty(PIECE, id("one_texture"), true);
        for (int i = 0; i < FACES.length; i++) {
            textures[i] = event.registerIntegerProperty(PIECE, id(FACES[i]), 0, mostTextures, 0);
            frames[i] = event.registerIntegerProperty(PIECE, id(FACES[i] + "_frames"), 1, MOST_FRAMES, 1);
        }
        ready = true;
    }

    /** On one of Geyser's threads, as an entity is about to be sent to a Bedrock player. */
    private void onSpawn(ServerSpawnEntityEvent event) {
        Vector place = pieces.cubePlace(event.uuid());
        if (place != null) {
            event.definition(solid);
            event.preSpawnConsumer(entity -> move(entity, place));
            return;
        }
        Look look = looks.get(event.uuid());
        if (look != null) {
            event.definition(piece);
            event.preSpawnConsumer(entity -> dress(entity, look));
        }
    }

    /**
     * Puts a cube where it belongs. The game says shulkers are in the middle of their block, and Java players see it
     * where its seat is, but Geyser leaves the seat out. Its API can't move entities, so this uses Geyser's own method.
     */
    private void move(GeyserEntity entity, Vector place) {
        try {
            entity.getClass().getMethod("setPosition", Vector3f.class)
                .invoke(entity, Vector3f.from(place.getX(), place.getY(), place.getZ()));
        } catch (ReflectiveOperationException e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Pieces won't be solid in the right places for Bedrock players: " + e);
            }
        }
    }

    private void dress(GeyserEntity entity, Look look) {
        entity.override(GeyserEntityDataTypes.SCALE, 1f); // Geyser shrinks text displays to nothing
        entity.override(GeyserEntityDataTypes.WIDTH, 0f);
        entity.override(GeyserEntityDataTypes.HEIGHT, 0f);
        entity.updatePropertiesBatched(update -> {
            update.update(width, look.width());
            update.update(height, look.height());
            update.update(depth, look.depth());
            update.update(material, look.material());
            update.update(oneTexture, look.oneTexture());
            for (int i = 0; i < FACES.length; i++) {
                update.update(textures[i], look.textures()[i]);
                update.update(frames[i], look.frames()[i]);
            }
        }, false); // so they go out with the entity, not before it
    }

    /** Gives every Bedrock player the pieces nearest them. */
    void update() {
        if (!ready) {
            return;
        }
        Map<UUID, View> before = Map.copyOf(views);
        views.clear();
        List<Player> players = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (GeyserApi.api().connectionByUuid(player.getUniqueId()) == null) {
                continue;
            }
            players.add(player);
            Location at = player.getLocation().toBlockLocation();
            at.setRotation(0, 0);
            View last = before.get(player.getUniqueId());
            views.put(player.getUniqueId(), last != null && last.changes == pieces.changes() && last.at.equals(at) ? last
                : new View(at, pieces.changes(), new HashSet<>(pieces.nearest(at, plugin.settings().viewDistance(),
                    plugin.settings().bedrockPieces()))));
        }
        Set<Piece> wanted = new HashSet<>();
        views.values().forEach(view -> wanted.addAll(view.pieces));
        helpers.entrySet().removeIf(entry -> {
            if (wanted.contains(entry.getKey()) && entry.getValue().isValid()) {
                return false;
            }
            remove(entry.getValue());
            return true;
        });
        for (Player player : players) {
            View view = views.get(player.getUniqueId());
            helpers.forEach((shown, helper) -> {
                if (!view.pieces.contains(shown)) {
                    player.hideEntity(plugin, helper);
                }
            });
            for (Piece shown : view.pieces) {
                TextDisplay helper = helpers.computeIfAbsent(shown, this::help);
                if (helper != null) {
                    player.showEntity(plugin, helper);
                }
            }
        }
    }

    private TextDisplay help(Piece shown) {
        int[][] numbers = faces.get(shown.material());
        if (numbers == null) {
            return null; // a block newer than the pack
        }
        Box box = shown.box();
        float u = Box.UNITS;
        Look look = new Look((box.x2() - box.x1()) / u, (box.y2() - box.y1()) / u, (box.z2() - box.z1()) / u,
            numbers[0], numbers[1], numbers[2][0]);
        Location at = shown.display().getLocation().toBlockLocation()
            .add((box.x1() + box.x2()) / u / 2, box.y1() / u, (box.z1() + box.z2()) / u / 2);
        at.setRotation(0, 0);
        return at.getWorld().spawn(at, TextDisplay.class, helper -> {
            helper.setPersistent(false);
            helper.setVisibleByDefault(false);
            helper.setViewRange(0);
            helper.setBackgroundColor(Color.fromARGB(0));
            looks.put(helper.getUniqueId(), look);
        });
    }

    private void remove(TextDisplay helper) {
        looks.remove(helper.getUniqueId());
        helper.remove();
    }

    void close() {
        ready = false;
        helpers.values().forEach(this::remove);
        helpers.clear();
        GeyserApi.api().eventBus().unregisterAll(EventRegistrar.of(plugin));
    }
}
