package net.aristia.smallblocks;

import java.io.IOException;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

/** Blocks cut into slabs, panels, covers, quarter blocks, strips, posts and corners that share a block space. */
public final class SmallBlocks extends JavaPlugin {
    private Settings settings;
    private Pieces pieces;
    private Items items;
    private Building building;
    private Bedrock bedrock;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.read(getConfig(), getLogger());
        pieces = new Pieces(this);
        items = new Items(this);
        building = new Building(this, pieces, items);
        getServer().getPluginManager().registerEvents(new Events(this, pieces, items, building), this);
        if (settings.resourcePack()) {
            try {
                getServer().getPluginManager().registerEvents(new Pack(this), this);
            } catch (IOException e) {
                getLogger().warning("Players won't be offered the inventory pictures: " + e);
            }
        }
        if (settings.bedrockPieces() > 0 && getServer().getPluginManager().isPluginEnabled("Geyser-Spigot")) {
            try {
                bedrock = new Bedrock(this, pieces, items);
                getServer().getScheduler().runTaskTimer(this, bedrock::update, 20, 10);
            } catch (IOException | RuntimeException | LinkageError e) {
                getLogger().warning("Bedrock players won't see pieces: this was made for Geyser 2.13. " + e);
            }
        }
        Menu menu = new Menu(this, items);
        getServer().getPluginManager().registerEvents(menu, this);
        registerCommand("smallblocks", "Pick small blocks in creative mode", menu);
        for (World world : getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                if (chunk.isEntitiesLoaded()) {
                    pieces.load(java.util.List.of(chunk.getEntities()));
                }
            }
        }
        long start = System.nanoTime();
        int recipes = items.addRecipes();
        getLogger().info("Added " + recipes + " stonecutter recipes in " + (System.nanoTime() - start) / 1_000_000 + " ms");
        getServer().getScheduler().runTaskTimer(this, () -> {
            pieces.loadAdded();
            pieces.solidifyNearPlayers();
            pieces.checkNeighbours();
            building.updatePreviews();
        }, 1, 2);
    }

    @Override
    public void onDisable() {
        if (building != null) {
            building.close();
            if (bedrock != null) {
                bedrock.close();
            }
            pieces.close();
            items.removeRecipes();
        }
    }

    Settings settings() {
        return settings;
    }

    Pieces pieces() {
        return pieces;
    }

    Items items() {
        return items;
    }
}
