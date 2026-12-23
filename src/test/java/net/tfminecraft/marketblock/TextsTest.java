package net.tfminecraft.marketblock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Channel;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;

@ExtendWith(Said.class)
class TextsTest {
    private static final Pattern KEY = Pattern.compile("\"([a-z-]+\\.(?!yml\")[a-z-]+)\"");
    private static final Set<String> SETTINGS = Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");
    /** Texts of the menus, which have no type or channel. */
    private static final Set<String> MENUS = Set.of("category", "trade");
    private static final Set<String> STAFF = Set.of("command", "create");
    private static final Set<String> ALWAYS = Set.of("sale.not-paid", "sale.review");

    @TempDir Path dir;
    private final Plugin plugin = mock(Plugin.class);
    private final Player player = mock(Player.class);

    @BeforeEach
    void messages() throws IOException {
        when(plugin.getName()).thenReturn("MarketBlock");
        when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("MarketBlockTextsTest"));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(plugin.getResource(anyString())).thenAnswer(call -> TextsTest.class.getResourceAsStream("/" + call.getArgument(0)));
        load("");
    }

    private void load(String live) throws IOException {
        Files.writeString(dir.resolve("messages.yml"), live);
        Texts.load(plugin);
    }

    private static YamlConfiguration shipped() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
    }

    private static Set<String> keys() {
        YamlConfiguration yaml = shipped();
        Set<String> keys = new TreeSet<>();
        for (String group : yaml.getKeys(false)) {
            for (String key : yaml.getConfigurationSection(group).getKeys(false)) keys.add(group + "." + key);
        }
        return keys;
    }

    private static String group(String key) {
        return key.substring(0, key.indexOf('.'));
    }

    @Test
    void everyKeyInCodeExistsAndEveryKeyInTheFileIsUsed() throws IOException {
        Set<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                // Texts.java only repeats keys that others send.
                String code = Files.readString(file);
                if (file.endsWith("Texts.java") || !code.contains("Texts.")) continue;
                Matcher key = KEY.matcher(code);
                while (key.find()) used.add(key.group(1));
            }
        }
        used.remove("marketblock.admin");
        assertEquals(keys(), used);
        assertTrue(keys().containsAll(ALWAYS));
        YamlConfiguration yaml = shipped();
        for (String key : keys()) assertEquals(!MENUS.contains(group(key)), yaml.isSet(key + ".type"), key);
        assertEquals(List.of(), Texts.problems());
    }

    @Test
    void noTextIsNamedLikeASetting() {
        YamlConfiguration yaml = shipped();
        for (String key : yaml.getKeys(true)) {
            ConfigurationSection section = yaml.getConfigurationSection(key);
            if (section != null && !section.isSet("text")) {
                assertTrue(Collections.disjoint(SETTINGS, section.getKeys(false)), key);
            }
        }
    }

    @Test
    void everythingSentIsInChatSilentAndOnlyStaffSeeThePluginName() {
        PluginMessages messages = PluginMessages.bundled(MarketBlock.class);
        YamlConfiguration yaml = shipped();
        for (String key : keys()) {
            if (MENUS.contains(group(key))) continue;
            Message message = messages.get(key, MessageType.INFO);
            assertEquals(Set.of(Channel.CHAT), message.channels(), key);
            // No text had a sound of its own; the plugin plays one for a sale.
            if (message.type() == MessageType.ERROR) assertEquals("none", yaml.getString(key + ".sound"), key);
            assertTrue(message.type() != MessageType.STAFF || STAFF.contains(group(key)), key);
            if (message.type() == MessageType.PROMPT) assertTrue(message.plain().contains("cancel"), key);
        }
    }

    @Test
    void blankTextsAreNotShownUnlessASaleWentWrong() throws IOException {
        for (String blank : List.of("", " ")) {
            YamlConfiguration live = new YamlConfiguration();
            for (String key : keys()) live.set(key, blank);
            load(live.saveToString());
            for (String key : keys()) {
                Said.sent().clear();
                Texts.send(player, key, Arg.text("id", "a"), Arg.text("value", "b"));
                assertEquals(ALWAYS.contains(key) ? 1 : 0, Said.to(player).size(), key);
            }
            assertEquals(List.of(), Texts.lore("category.lore"));
            assertEquals(List.of(), Texts.click("trade.click"));
        }
    }

    @Test
    void aTextThatFailsNeverStopsWhatCameWithIt() {
        Arg broken = null;
        assertDoesNotThrow(() -> Texts.send(player, "receipt.sold", broken));
        assertEquals(List.of(), Said.to(player));
        assertEquals(Component.empty(), Texts.item("trade.name", broken));
        assertEquals(Component.empty(), Texts.title("trade.title", broken));
        assertEquals(List.of(), Texts.lore("trade.lore", broken));
    }

    @Test
    void aFileThatCannotBeUsedLeavesTheTextsThatWereThere() throws IOException {
        Plugin failing = mock(Plugin.class);
        when(failing.getDataFolder()).thenThrow(new IllegalStateException("no folder"));
        assertDoesNotThrow(() -> Texts.load(failing));
        Texts.send(player, "sale.gone");
        assertEquals("The market no longer buys this.", Said.next(player));

        PluginMessages unusable = mock(PluginMessages.class);
        doThrow(new IllegalStateException("no disk")).when(unusable).reload();
        try (var loader = mockStatic(PluginMessages.class)) {
            loader.when(() -> PluginMessages.load(plugin)).thenReturn(unusable);
            Texts.load(plugin);
        }
        assertDoesNotThrow(Texts::reload);
    }

    @Test
    void namesAreShownAsTheyAreAndWhiteOnesTakeTheColourOfTheTitle() {
        String typed = "<red>&cAsh<click:run_command:/x>";
        assertTrue(Said.coloured(Texts.item("trade.name", Texts.name("item", typed, "#123456"), Texts.number("amount", 64)))
                .startsWith("§x§1§2§3§4§5§6" + typed));
        assertEquals("§6" + typed, Said.coloured(Texts.item("category.name", Texts.coloured("category", "§6" + typed)))
                .replaceFirst(".*: ", ""));
        assertEquals("§x§6§b§4§a§1§2Wood Trades", Said.coloured(Texts.title("trade.title", Texts.titleName("category", "Wood", "#ffffff"))));
        assertEquals("§x§6§b§4§a§1§2Wood Trades", Said.coloured(Texts.title("trade.title", Texts.titleName("category", "Wood", "#nothex"))));
    }

    @Test
    void wholeNumbersHaveNoDecimals() {
        for (var number : java.util.Map.of(64.0, "64", 0.6, "0.6", 12.34, "12.34", 0.0, "0").entrySet()) {
            Texts.send(player, "receipt.tax", Texts.number("tax", number.getKey()));
            assertEquals("■ Tax: " + number.getValue() + "d", Said.next(player));
        }
    }
}
