package net.aristia.smallblocks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Pieces as items, and cutting them in a stonecutter. */
final class Items {
    /** What a piece item says it is. */
    record Held(Shape shape, Material material) {
    }

    /**
     * What pieces really are. Not a block, or the game would show a full one for a moment when placing. Echo
     * shards can't be eaten, traded or sold; the only recipe that takes them is blocked for pieces.
     */
    static final Material BASE = Material.ECHO_SHARD;

    private final SmallBlocks plugin;
    private final NamespacedKey key;
    private final List<Material> blocks;
    private final List<NamespacedKey> recipes = new ArrayList<>();

    Items(SmallBlocks plugin) {
        this.plugin = plugin;
        key = new NamespacedKey(plugin, "item");
        blocks = Arrays.stream(Material.values()).filter(plugin.settings()::canCut).toList();
    }

    ItemStack create(Shape shape, Material material, int amount) {
        ItemStack item = new ItemStack(BASE, amount);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(Component.translatable(material.translationKey()).append(Component.text(" " + shape.label)));
        meta.setItemModel(looksLike(shape, material).getKey());
        meta.setRarity(ItemRarity.COMMON);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, shape.id() + ";" + material.name());
        item.setItemMeta(meta);
        return item;
    }

    Held read(ItemStack item) {
        if (item == null || item.getType() != BASE || !item.hasItemMeta()) {
            return null;
        }
        String saved = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (saved == null) {
            return null;
        }
        String[] parts = saved.split(";");
        Material material = Material.matchMaterial(parts[1]);
        return material == null ? null : new Held(Shape.byId(parts[0]), material);
    }

    /** Takes the shimmer off pieces made before 1.2.0, so they stack with new ones. */
    void removeShimmer(Inventory inventory) {
        for (ItemStack item : inventory.getContents()) {
            if (read(item) != null && item.getItemMeta().hasEnchantmentGlintOverride()) {
                item.editMeta(meta -> meta.setEnchantmentGlintOverride(null));
            }
        }
    }

    /** The nearest thing the game has a picture of, or the block itself, for players without the resource pack. */
    private static Material looksLike(Shape shape, Material material) {
        String ending = switch (shape) {
            case SLAB -> "_SLAB";
            case PANEL -> "_TRAPDOOR";
            case COVER -> "_PRESSURE_PLATE";
            case QUARTER_BLOCK -> "_STAIRS";
            case POST -> "_FENCE";
            case CORNER -> "_BUTTON";
            case STRIP -> null;
        };
        if (ending == null) {
            return material;
        }
        String name = material.name();
        String family = name.endsWith("_PLANKS") ? name.substring(0, name.length() - 7)
            : name.endsWith("BRICKS") || name.endsWith("TILES") ? name.substring(0, name.length() - 1) : name;
        for (String candidate : shape == Shape.POST ? new String[] {ending, "_WALL"} : new String[] {ending}) {
            Material found = Material.getMaterial(family + candidate);
            if (found != null && found.isItem()) {
                return found;
            }
        }
        return material;
    }

    /** Every block that can be cut. */
    List<Material> blocks() {
        return blocks;
    }

    int addRecipes() {
        for (Material material : blocks) {
            for (Shape shape : plugin.settings().shapes()) {
                NamespacedKey id = new NamespacedKey(plugin, material.getKey().getKey() + "_" + shape.id());
                StonecuttingRecipe recipe = new StonecuttingRecipe(id, create(shape, material, shape.perBlock),
                    new RecipeChoice.MaterialChoice(material));
                if (Bukkit.addRecipe(recipe, false)) {
                    recipes.add(id);
                }
            }
        }
        Bukkit.updateRecipes();
        return recipes.size();
    }

    void removeRecipes() {
        recipes.forEach(id -> Bukkit.removeRecipe(id, false));
        recipes.clear();
    }
}
