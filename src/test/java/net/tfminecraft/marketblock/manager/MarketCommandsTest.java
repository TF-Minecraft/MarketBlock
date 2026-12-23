package net.tfminecraft.marketblock.manager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.tfminecraft.marketblock.Said;
import org.bukkit.ChatColor;
import net.tfminecraft.marketblock.MarketBlock;
import net.tfminecraft.marketblock.MarketTestSupport;
import net.tfminecraft.marketblock.database.TradeDatabase;
import net.tfminecraft.marketblock.loader.TradeLoader;
import net.tfminecraft.marketblock.manager.commands.ConversationManager;
import net.tfminecraft.marketblock.manager.commands.TabCompletion;
import net.tfminecraft.marketblock.trade.Category;
import net.tfminecraft.marketblock.trade.Trade;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

class MarketCommandsTest extends MarketTestSupport {
    @Test
    void permissionsUsageReloadAndPlayerOnlyBranchesKeepTheirContracts() {
        var manager = new CommandManager();
        var command = mock(Command.class);
        var console = mock(CommandSender.class);
        when(command.getName()).thenReturn("other");
        assertTrue(manager.onCommand(console, command, "", new String[0]));
        verifyNoInteractions(console);
        when(command.getName()).thenReturn("marketblock");
        when(console.hasPermission(CommandManager.ADMIN_PERMISSION)).thenReturn(true);
        assertTrue(manager.onCommand(console, command, "", new String[0]));
        assertEquals("Usage: /marketblock <add|delete|reset|resetall|reload>", Said.next(console));
        assertTrue(manager.onCommand(console, command, "", new String[] {"add"}));
        verify(console).sendMessage(argThat((String text) -> "Only players can use this command.".equals(ChatColor.stripColor(text))));
        var player = server.addPlayer();
        player.setOp(true);
        try (var plugins = mockStatic(JavaPlugin.class)) {
            plugins.when(() -> JavaPlugin.getPlugin(MarketBlock.class)).thenReturn(plugin);
            assertTrue(manager.onCommand(console, command, "", new String[] {"reload"}));
            assertTrue(manager.onCommand(player, command, "", new String[] {"reload"}));
            verify(plugin).reload();
            verify(plugin).reload(player);
        }
        assertFalse(manager.onCommand(player, command, "", new String[] {"unknown"}));
        assertTrue(manager.onCommand(player, command, "", new String[] {"add"}));
        assertTrue(Said.next(player).contains("hold an item"));
        player.getInventory().setItemInMainHand(new ItemStack(Material.STONE, 4));
        assertTrue(manager.onCommand(player, command, "", new String[] {"add"}));
        var conversation = ConversationManager.getConversation(player);
        assertNotNull(conversation);
        assertEquals(4, conversation.getItem().getAmount());
        assertTrue(Said.next(player).contains("trade ID"));
        ConversationManager.endConversation(player);
    }

    @Test
    void resetsAndDeletionKeepTheTradeIndexCategoryAndDiskInSync() {
        var manager = new CommandManager();
        var command = mock(Command.class);
        when(command.getName()).thenReturn("marketblock");
        var player = server.addPlayer();
        player.setOp(true);
        var category = new Category();
        var trade = new Trade("oak", category, 2, 20, 1, "v.oak_log", 2, 64, 0);
        TradeLoader.getTrades().put("oak", trade);
        for (String sub : List.of("reset", "delete")) {
            assertTrue(manager.onCommand(player, command, "", new String[] {sub}));
            assertTrue(Said.next(player).contains("specify the trade ID"));
            assertTrue(manager.onCommand(player, command, "", new String[] {sub, "missing"}));
            assertTrue(Said.next(player).contains("No trade found"));
        }
        assertTrue(manager.onCommand(player, command, "", new String[] {"reset", "oak"}));
        assertEquals(10, trade.getDemand());
        assertTrue(Said.next(player).contains("has been reset"));
        trade.setDemand(1);
        assertTrue(manager.onCommand(player, command, "", new String[] {"resetall"}));
        assertEquals(10, trade.getDemand());
        assertEquals("Reset 1 trades.", Said.next(player));
        try (var database = mockStatic(TradeDatabase.class)) {
            assertTrue(manager.onCommand(player, command, "", new String[] {"delete", "oak"}));
            database.verify(() -> TradeDatabase.deleteTrade(trade));
            assertNull(TradeLoader.getTradeById("oak"));
            assertTrue(category.getTrades().isEmpty());
            assertTrue(Said.next(player).contains("has been deleted"));
        }
    }

    @Test
    void completionRespectsCommandPermissionPrefixAndTradeArguments() {
        var completion = new TabCompletion();
        var command = mock(Command.class);
        var sender = mock(CommandSender.class);
        when(command.getName()).thenReturn("other");
        assertTrue(completion.onTabComplete(sender, command, "", new String[] {""}).isEmpty());
        when(command.getName()).thenReturn("marketblock");
        assertTrue(completion.onTabComplete(sender, command, "", new String[] {""}).isEmpty());
        when(sender.hasPermission(CommandManager.ADMIN_PERMISSION)).thenReturn(true);
        assertEquals(List.of("reload"), completion.onTabComplete(sender, command, "", new String[] {"RE"}));
        assertEquals(List.of("reload"), completion.onTabComplete(sender, command, "", new String[] {""}));
        var player = server.addPlayer();
        player.setOp(true);
        assertEquals(List.of("reload", "reset", "resetall"), completion.onTabComplete(player, command, "", new String[] {"RE"}));
        TradeLoader.getTrades().put("oak", new Trade("oak", new Category(), 2, 20, 1, "v.oak_log", 2, 64, 0));
        assertEquals(List.of("oak"), completion.onTabComplete(player, command, "", new String[] {"delete", ""}));
        assertEquals(List.of("oak"), completion.onTabComplete(player, command, "", new String[] {"reset", ""}));
        TradeLoader.getTrades().put("Iron", new Trade("Iron", new Category(), 2, 20, 1, "v.iron_ingot", 2, 64, 0));
        for (String action : List.of("delete", "reset")) {
            assertEquals(List.of("oak"), completion.onTabComplete(player, command, "", new String[] {action, "O"}));
            assertEquals(List.of("Iron"), completion.onTabComplete(player, command, "", new String[] {action, "ir"}));
            assertTrue(completion.onTabComplete(player, command, "", new String[] {action, "zzz"}).isEmpty());
            assertTrue(completion.onTabComplete(sender, command, "", new String[] {action, ""}).isEmpty());
        }
        assertTrue(completion.onTabComplete(sender, command, "", new String[] {"add", ""}).isEmpty());
        assertTrue(completion.onTabComplete(sender, command, "", new String[0]).isEmpty());
        assertTrue(completion.onTabComplete(sender, command, "", new String[] {"reset", "oak", "extra"}).isEmpty());
    }
}
