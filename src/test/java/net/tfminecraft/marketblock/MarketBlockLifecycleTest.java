package net.tfminecraft.marketblock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import net.tfminecraft.marketblock.database.TradeDatabase;
import net.tfminecraft.marketblock.loader.CategoryLoader;
import net.tfminecraft.marketblock.loader.ConfigLoader;
import net.tfminecraft.marketblock.loader.TradeLoader;
import net.tfminecraft.marketblock.manager.TradeManager;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.MockBukkit;

@ExtendWith(Said.class)
class MarketBlockLifecycleTest {
    @Test
    void enableCreatesDefaultsRegistersListenersAndStartsDemandReloadPreservesFiles() throws Exception {
        var previous = MarketBlock.plugin;
        MockBukkit.mock();
        try (var config = mockConstruction(ConfigLoader.class);
             var categories = mockConstruction(CategoryLoader.class);
             var trades = mockConstruction(TradeLoader.class);
             var managers = mockConstruction(TradeManager.class);
             var database = mockStatic(TradeDatabase.class)) {
            var plugin = MockBukkit.load(MarketBlock.class);
            assertSame(plugin, MarketBlock.plugin);
            assertNotNull(plugin.getCommand("marketblock").getExecutor());
            assertNotNull(plugin.getCommand("marketblock").getTabCompleter());
            assertTrue(Files.isDirectory(plugin.getDataFolder().toPath().resolve("data")));
            for (String name : List.of("config.yml", "categories.yml", "trades.yml")) {
                assertTrue(Files.isRegularFile(plugin.getDataFolder().toPath().resolve(name)));
            }
            var texts = plugin.getDataFolder().toPath().resolve("messages.yml");
            assertTrue(Files.readAllLines(texts).stream().allMatch(line -> line.startsWith("#")), "only changes belong in it");
            assertTrue(Files.readString(texts.resolveSibling("messages-default.yml")).contains("Sold <val>{amount}"));
            verify(managers.constructed().getFirst()).start();
            var marker = plugin.getDataFolder().toPath().resolve("config.yml");
            Files.writeString(marker, "market-block: preserved\n");
            plugin.createFolders();
            plugin.createConfigs();
            assertEquals("market-block: preserved\n", Files.readString(marker));
            Player player = mock(Player.class);
            plugin.reload(player);
            assertEquals(List.of("Reloading...", "Reloaded!"), Said.to(player));
            Said.sent().clear();
            Files.writeString(texts, "sale: {gone: 'Closed.', gone-too: 'x'}");
            plugin.reload(player);
            assertEquals(List.of("Reloading...", "Reloaded!", "messages.yml has 1 problem(s):",
                    "sale.gone-too: the plugin has no such text"), Said.to(player));
            Said.sent().clear();
            Files.writeString(texts, "sale: [broken");
            plugin.reload(player);
            Texts.send(player, "sale.gone");
            assertEquals("Closed.", Said.last(player), "a file that cannot be read keeps the texts it had");
            Files.writeString(texts, "");
            verify(config.constructed().getFirst(), times(4)).load(marker.toFile());
            verify(categories.constructed().getFirst(), times(4)).load(plugin.getDataFolder().toPath().resolve("categories.yml").toFile());
            verify(trades.constructed().getFirst(), times(4)).loadTrades();
            verify(managers.constructed().getFirst(), times(3)).rescheduleDemandCycle();
            plugin.onDisable();
            database.verify(TradeDatabase::saveDemand);
            try (var paths = Files.walk(plugin.getDataFolder().toPath())) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
            plugin.createFolders();
            assertTrue(Files.isDirectory(plugin.getDataFolder().toPath().resolve("data")));
            MockBukkit.unmock();
        } finally {
            if (MockBukkit.isMocked()) MockBukkit.unmock();
            MarketBlock.plugin = previous;
        }
    }

    @Test
    void aStartThatFailsBeforeTheTradesAreReadLeavesTheSavedDemandAlone() {
        var previous = MarketBlock.plugin;
        MockBukkit.mock();
        try (var texts = mockStatic(Texts.class); var database = mockStatic(TradeDatabase.class)) {
            texts.when(() -> Texts.load(any())).thenThrow(new NoClassDefFoundError("messages"));
            try {
                MockBukkit.load(MarketBlock.class);
            } catch (Throwable failed) {
                // Like the server, which then disables the plugin.
            }
            MarketBlock.plugin.onDisable();
            database.verifyNoInteractions();
        } finally {
            MockBukkit.unmock();
            MarketBlock.plugin = previous;
        }
    }
}
