package net.aristia.smallblocks;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** /smallblocks: a creative-mode menu to pick a block, then a piece of it. A word after it filters the blocks. */
final class Menu implements BasicCommand, Listener {
    static final String PERMISSION = "smallblocks.menu";
    private static final int PER_PAGE = 45;
    private static final int BACK = 45;
    private static final int NEXT = 53;
    private static final int STACK = 64;

    /** An open menu: a page of blocks, or one block's pieces when {@code block} is set. */
    private static final class Page implements InventoryHolder {
        final List<Material> blocks;
        final int number;
        final Material block;
        Inventory inventory;

        Page(List<Material> blocks, int number, Material block) {
            this.blocks = blocks;
            this.number = number;
            this.block = block;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final SmallBlocks plugin;
    private final Items items;
    private final List<Shape> shapes;

    Menu(SmallBlocks plugin, Items items) {
        this.plugin = plugin;
        this.items = items;
        shapes = List.copyOf(plugin.settings().shapes());
    }

    @Override
    public String permission() {
        return PERMISSION;
    }

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        if (!(source.getExecutor() instanceof Player player)) {
            source.getSender().sendMessage("Only players can open this menu.");
            return;
        }
        if (!allowed(player)) {
            player.sendMessage(Component.text("This menu is for creative mode. In survival, cut blocks in a stonecutter."));
            return;
        }
        String search = String.join("_", args).toUpperCase(Locale.ROOT);
        List<Material> found = items.blocks().stream().filter(m -> m.name().contains(search)).toList();
        if (found.isEmpty()) {
            player.sendMessage(Component.text("No block that can be cut matches \"" + String.join(" ", args) + "\"."));
            return;
        }
        showBlocks(player, found, 0);
    }

    private static boolean allowed(Player player) {
        return player.getGameMode() == GameMode.CREATIVE && player.hasPermission(PERMISSION);
    }

    private void showBlocks(Player player, List<Material> blocks, int number) {
        int pages = (blocks.size() + PER_PAGE - 1) / PER_PAGE;
        Page page = new Page(blocks, number, null);
        String title = "Small blocks" + (pages > 1 ? " (" + (number + 1) + "/" + pages + ")" : "");
        page.inventory = Bukkit.createInventory(page, 54, Component.text(title));
        for (int i = 0; i < PER_PAGE && number * PER_PAGE + i < blocks.size(); i++) {
            page.inventory.setItem(i, new ItemStack(blocks.get(number * PER_PAGE + i)));
        }
        if (number > 0) {
            page.inventory.setItem(BACK, button("Previous page"));
        }
        if (number + 1 < pages) {
            page.inventory.setItem(NEXT, button("Next page"));
        }
        player.openInventory(page.inventory);
    }

    private void showPieces(Player player, Page from, Material block) {
        Page page = new Page(from.blocks, from.number, block);
        page.inventory = Bukkit.createInventory(page, 54, Component.translatable(block.translationKey()));
        for (int i = 0; i < shapes.size(); i++) {
            page.inventory.setItem(i, items.create(shapes.get(i), block, 1));
        }
        page.inventory.setItem(BACK, button("Back to blocks"));
        player.openInventory(page.inventory);
    }

    private static ItemStack button(String text) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(Component.text(text));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Page page)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != page.inventory || event.getCurrentItem() == null
            || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getSlot();
        // Opening another menu has to wait until this click is finished.
        Bukkit.getScheduler().runTask(plugin, () -> choose(player, page, slot));
    }

    @EventHandler
    void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Page) {
            event.setCancelled(true);
        }
    }

    private void choose(Player player, Page page, int slot) {
        if (player.getOpenInventory().getTopInventory() != page.inventory) {
            return; // closed since, or a second click on the same menu
        }
        if (!allowed(player)) {
            player.closeInventory();
            return;
        }
        if (page.block != null) {
            if (slot == BACK) {
                showBlocks(player, page.blocks, page.number);
            } else if (slot < shapes.size()
                && !player.getInventory().addItem(items.create(shapes.get(slot), page.block, STACK)).isEmpty()) {
                player.sendActionBar(Component.text("Your inventory is full"));
            }
        } else if (slot == BACK) {
            showBlocks(player, page.blocks, page.number - 1);
        } else if (slot == NEXT) {
            showBlocks(player, page.blocks, page.number + 1);
        } else {
            showPieces(player, page, page.blocks.get(page.number * PER_PAGE + slot));
        }
    }
}
