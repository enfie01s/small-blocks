package net.aristia.smallblocks;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.block.TileState;
import org.bukkit.configuration.file.FileConfiguration;

/** config.yml. */
record Settings(Set<Shape> shapes, int maxPieces, int maxCubes, double solidDistance, double viewDistance,
                Set<Material> blocked, boolean resourcePack, int bedrockPieces) {
    private static final Set<Material> NEVER = EnumSet.of(Material.TNT, Material.BEDROCK, Material.BARRIER,
        Material.SPAWNER, Material.END_PORTAL_FRAME, Material.REINFORCED_DEEPSLATE, Material.BUDDING_AMETHYST);

    static Settings read(FileConfiguration config, Logger log) {
        Set<Shape> shapes = EnumSet.noneOf(Shape.class);
        for (String id : config.getStringList("shapes")) {
            try {
                shapes.add(Shape.byId(id));
            } catch (IllegalArgumentException e) {
                log.warning("config.yml: no shape called " + id);
            }
        }
        Set<Material> blocked = EnumSet.noneOf(Material.class);
        for (String id : config.getStringList("blocked-blocks")) {
            Material material = Material.matchMaterial(id);
            if (material == null) {
                log.warning("config.yml: no block called " + id);
            } else {
                blocked.add(material);
            }
        }
        return new Settings(shapes, config.getInt("max-pieces-per-chunk"), config.getInt("max-solid-cubes-per-chunk"),
            Math.clamp(config.getDouble("solid-distance"), 3, 16), Math.clamp(config.getDouble("view-distance"), 8, 128),
            blocked, config.getBoolean("resource-pack"),
            Math.clamp(config.getInt("bedrock-pieces"), 0, 1000));
    }

    /** Plain full blocks, and glass. */
    @SuppressWarnings("deprecation") // isInteractable is only a guess for some blocks, which is fine here
    boolean canCut(Material m) {
        if (m.isLegacy() || !m.isBlock() || !m.isItem() || NEVER.contains(m) || blocked.contains(m)) {
            return false;
        }
        String name = m.name().toUpperCase(Locale.ROOT);
        if (name.startsWith("INFESTED_") || name.contains("COMMAND_BLOCK")) {
            return false;
        }
        boolean glass = name.endsWith("GLASS");
        return (glass || m.isOccluding()) && m.isSolid() && !m.hasGravity() && !m.isInteractable()
            && !(m.createBlockData().createBlockState() instanceof TileState);
    }
}
