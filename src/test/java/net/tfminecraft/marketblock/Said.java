package net.tfminecraft.marketblock;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.tfminecraft.tlibs.feedback.SentMessages;

/** What the plugin said during the running test, without colours. Fails a test that leaves a placeholder open. */
public final class Said implements BeforeEachCallback, AfterEachCallback {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[a-z-]+}");
    private static final Map<CommandSender, Integer> READ = new HashMap<>();
    private static SentMessages sent;

    @Override
    public void beforeEach(ExtensionContext context) {
        READ.clear();
        Texts.messages = Texts.BUNDLED;
        sent = SentMessages.record();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        sent.close();
        for (var one : sent.all()) assertFalse(PLACEHOLDER.matcher(one.message().plain()).find(), one::toString);
    }

    public static SentMessages sent() {
        return sent;
    }

    /** Every message this one got, oldest first. */
    public static List<String> to(CommandSender one) {
        return sent.all().stream().filter(message -> message.to().equals(one)).map(message -> message.message().plain()).toList();
    }

    /** The next message this one got that the test has not looked at, or null. */
    public static String next(CommandSender one) {
        int read = READ.merge(one, 1, Integer::sum) - 1;
        List<String> all = to(one);
        if (read < all.size()) return all.get(read);
        READ.put(one, all.size());
        return null;
    }

    public static String last(CommandSender one) {
        List<String> all = to(one);
        return all.isEmpty() ? null : all.getLast();
    }

    public static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    /** With section codes, to check the colours. */
    public static String coloured(Component text) {
        return LegacyComponentSerializer.builder().hexColors().useUnusualXRepeatedCharacterHexFormat().build().serialize(text);
    }

    public static String name(ItemStack item) {
        return plain(item.getItemMeta().displayName());
    }

    public static List<String> lore(ItemStack item) {
        return item.getItemMeta().lore().stream().map(Said::plain).toList();
    }
}
