package net.tfminecraft.marketblock.inventory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.tfminecraft.marketblock.Cache;
import net.tfminecraft.marketblock.MarketTestSupport;
import net.tfminecraft.marketblock.Said;
import net.tfminecraft.marketblock.Texts;
import net.tfminecraft.marketblock.inventory.holder.MBGUI;
import net.tfminecraft.marketblock.inventory.holder.MBHolder;
import net.tfminecraft.marketblock.loader.CategoryLoader;
import net.tfminecraft.marketblock.manager.InventoryManager;
import net.tfminecraft.marketblock.trade.Category;
import net.tfminecraft.marketblock.trade.Trade;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@SuppressWarnings("deprecation")
class MarketViewsTest extends MarketTestSupport {
    @BeforeEach
    void itemProvider() {
        Cache.slots = new ArrayList<>(List.of(0, 1));
        when(creator.getItemFromPath(anyString())).thenAnswer(i -> new ItemStack(Material.STONE));
    }

    @Test
    void categoriesHaveIdsNamesCountsAndFillEmptySlots() {
        var player = server.addPlayer();
        var category = new Category();
        CategoryLoader.categories.put(category.getId(), category);
        new InventoryManager().categoryView(null, player);
        var inventory = player.getOpenInventory().getTopInventory();
        assertEquals(54, inventory.getSize());
        assertEquals("§x§6§b§4§a§1§2Market Categories", player.getOpenInventory().getTitle());
        var holder = (MBHolder) inventory.getHolder();
        assertEquals(MBGUI.CATEGORY, holder.getType());
        assertEquals("none", holder.getId());
        assertNull(holder.getInventory());
        assertEquals("unknown", inventory.getItem(0).getItemMeta().getPersistentDataContainer()
            .get(new NamespacedKey(plugin, "category_id"), PersistentDataType.STRING));
        assertEquals("Category: Unknown Category", Said.name(inventory.getItem(0)));
        assertEquals(List.of("0 Trades", "Click to view"), Said.lore(inventory.getItem(0)));
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, inventory.getItem(53).getType());
        CategoryLoader.categories.clear();
        new InventoryManager().categoryView(inventory, player);
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, inventory.getItem(0).getType(), "Removed categories must disappear from a reused menu");
    }

    @Test
    void tradesSortByGroupShowFreshnessAndRemoveStaleOffersOnRefresh() {
        var player = server.addPlayer();
        var category = new Category();
        var late = new Trade("late", category, 10, 20, 1, "v.stone", 2, 16, 5);
        var early = new Trade("early", category, 10, 20, 1, "c.bread", 3, 8, 1);
        var named = new ItemStack(Material.BREAD);
        var meta = named.getItemMeta();
        meta.setDisplayName("§aBread");
        named.setItemMeta(meta);
        when(creator.getItemFromPath("c.bread")).thenReturn(named);
        new InventoryManager().tradeView(null, player, category);
        var inventory = player.getOpenInventory().getTopInventory();
        var key = new NamespacedKey(plugin, "trade_id");
        assertEquals("early", inventory.getItem(0).getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
        assertEquals("late", inventory.getItem(1).getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
        assertEquals("Unknown Category Trades", Said.plain(player.getOpenInventory().title()));
        assertEquals("Bread x8", Said.name(inventory.getItem(0)));
        assertEquals(List.of("Demand: [" + "|".repeat(20) + "]", "Price: 3d", "Fresh 100% · Stale 100% · Rotten 100%",
                " ", "Click to trade"), Said.lore(inventory.getItem(0)));
        assertEquals("Stone x16", Said.name(inventory.getItem(1)));
        assertEquals(List.of("Demand: [" + "|".repeat(20) + "]", "Price: 2d", " ", "Click to trade"),
                Said.lore(inventory.getItem(1)));
        assertEquals(Material.BARRIER, inventory.getItem(53).getType());
        assertEquals("Back", Said.name(inventory.getItem(53)));
        category.removeTrade(late);
        category.removeTrade(early);
        new InventoryManager().tradeView(inventory, player, category);
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, inventory.getItem(0).getType(), "Removed trades must disappear from open menus");
        assertEquals(Material.BARRIER, inventory.getItem(53).getType());
    }

    @Test
    void namesKeepTheColourOfTheirCategoryAndTheBarItsOwn() {
        var player = server.addPlayer();
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        config.set("name", "#123456Ores");
        var category = new Category("ores", config);
        CategoryLoader.categories.put("ores", category);
        new Trade("iron", category, 10, 20, 1, "v.stone", 2.5, 16, 0);
        new InventoryManager().tradeView(null, player, category);
        assertTrue(Said.coloured(player.getOpenInventory().title()).startsWith("§x§1§2§3§4§5§6Ores"));
        var meta = player.getOpenInventory().getTopInventory().getItem(0).getItemMeta();
        assertTrue(Said.coloured(meta.displayName()).startsWith("§x§1§2§3§4§5§6Stone"));
        assertTrue(Said.coloured(meta.lore().getFirst()).contains("§x§5§5§8§0§0§0" + "|".repeat(10) + "§x§1§c§2§a§0§0" + "|".repeat(10)));
        assertEquals("Price: 2.5d", Said.plain(meta.lore().get(1)));
        assertTrue(meta.lore().stream().allMatch(line -> line.style().decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC)
                != net.kyori.adventure.text.format.TextDecoration.State.TRUE));
        new InventoryManager().categoryView(null, player);
        assertTrue(Said.coloured(player.getOpenInventory().getTopInventory().getItem(0).getItemMeta().displayName()).endsWith("§x§1§2§3§4§5§6Ores"));
    }

    @Test
    void textsOfATradeAreReusedUntilAValueChangesOrTenSecondsPass() throws Exception {
        var player = server.addPlayer();
        var category = new Category();
        var trade = new Trade("sale", category, 10, 20, 1, "v.stone", 2, 16, 0);
        var view = new TradeView();
        var now = new AtomicLong();
        view.clock = now::get;
        view.tradeView(null, player, category);
        var inventory = player.getOpenInventory().getTopInventory();
        Files.writeString(directory.resolve("messages.yml"), "trade: {name: '{item}', lore: '{price}', click: ' '}");
        Texts.load(plugin);
        try {
            view.tradeView(inventory, player, category);
            assertEquals("Stone x16", Said.name(inventory.getItem(0)));
            trade.setDemand(20);
            view.tradeView(inventory, player, category);
            assertEquals("Stone", Said.name(inventory.getItem(0)));
            assertEquals(List.of("4", " "), Said.lore(inventory.getItem(0)));
            Files.writeString(directory.resolve("messages.yml"), "");
            Texts.reload();
            now.addAndGet(9_000_000_000L);
            view.tradeView(inventory, player, category);
            assertEquals("Stone", Said.name(inventory.getItem(0)));
            now.addAndGet(1_000_000_000L);
            view.tradeView(inventory, player, category);
            assertEquals("Stone x16", Said.name(inventory.getItem(0)));
        } finally {
            Files.writeString(directory.resolve("messages.yml"), "");
            Texts.reload();
        }
    }

    @Test
    void missingAndAirIconsUseVisibleFallbackAndConfiguredSlotCapacityIsRespected() {
        var player = server.addPlayer();
        var category = new Category();
        new Trade("missing", category, 1, 2, 0, "missing", 1, 1, 0);
        new Trade("air", category, 1, 2, 0, "air", 1, 1, 1);
        new Trade("overflow", category, 1, 2, 0, "overflow", 1, 1, 2);
        when(creator.getItemFromPath("missing")).thenReturn(null);
        when(creator.getItemFromPath("air")).thenReturn(new ItemStack(Material.AIR));
        new TradeView().tradeView(null, player, category);
        var inventory = player.getOpenInventory().getTopInventory();
        assertEquals(Material.GRAY_DYE, inventory.getItem(0).getType());
        assertEquals(Material.GRAY_DYE, inventory.getItem(1).getType());
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, inventory.getItem(2).getType());
    }
}
