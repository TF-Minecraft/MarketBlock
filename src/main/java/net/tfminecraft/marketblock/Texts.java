package net.tfminecraft.marketblock;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SharedText;

/**
 * Every text MarketBlock shows, from {@code messages.yml}. The file gives each sent text its type, and with it the
 * colour and the place on screen. Until {@link #load} the copy in the jar is used.
 *
 * <p>Nothing here throws. The receipt is sent between the payment and the drop in demand, so a text that failed there
 * would let a player sell without demand going down.
 */
public final class Texts {

    private static final LegacyComponentSerializer COLOURED = LegacyComponentSerializer.legacySection();
    private static final Logger LOGGER = Logger.getLogger("MarketBlock");
    static final PluginMessages BUNDLED = PluginMessages.bundled(MarketBlock.class);
    /** A sale that went wrong: a blank text in the server's file does not silence it. */
    private static final Set<String> ALWAYS = Set.of("sale.not-paid", "sale.review");
    private static final int WHITE = 0xFFFFFF;
    static volatile PluginMessages messages = BUNDLED;

    private Texts() {}

    public static void load(Plugin plugin) {
        try {
            messages = PluginMessages.load(plugin);
        } catch (RuntimeException | LinkageError failed) {
            LOGGER.log(Level.SEVERE, "Could not load messages.yml, using the shipped texts", failed);
        }
    }

    /** Reads the server's file again. A file that cannot be read keeps the texts it had. */
    public static void reload() {
        try {
            messages.reload();
        } catch (RuntimeException failed) {
            LOGGER.log(Level.SEVERE, "Could not reload messages.yml, keeping the texts it had", failed);
        }
    }

    /** Everything wrong with the server's file, for staff. */
    public static List<String> problems() {
        return messages.problems();
    }

    /** Sends a text, unless it is empty or only spaces. */
    public static void send(CommandSender to, String key, Arg... args) {
        try {
            Message message = messages.get(key, MessageType.INFO, args);
            if (message.plain().isBlank()) {
                if (!ALWAYS.contains(key)) return;
                message = BUNDLED.get(key, MessageType.INFO, args);
            }
            message.send(to);
        } catch (RuntimeException | LinkageError failed) {
            warn(key, failed);
        }
    }

    /** Sends wording every plugin shares, without the sound it has elsewhere. */
    @SuppressWarnings("deprecation")
    public static void send(CommandSender to, SharedText text) {
        Message message = messages.shared(text);
        if (!message.plain().isBlank()) to.sendMessage(message.legacy());
    }

    /** The text as item lore, or no line at all when it is blank. */
    public static List<Component> lore(String key, Arg... args) {
        return read(key, message -> message.plain().isBlank() ? List.of() : message.itemLines(), List.of(), args);
    }

    /** The text as the name of a button. */
    public static Component item(String key, Arg... args) {
        return read(key, Message::item, Component.empty(), args);
    }

    /** The text for a menu title, in the colours for light backgrounds. */
    public static Component title(String key, Arg... args) {
        return read(key, message -> message.onLightBackground().component(), Component.empty(), args);
    }

    /** The shared "Click to ..." line with the action from this key, or no line at all when that is blank. */
    public static List<Component> click(String key) {
        return read(key, message -> message.plain().isBlank() ? List.of()
                : messages.button("click", Arg.text("action", message.plain())).itemLines(), List.of());
    }

    /** The Back button every plugin shares. */
    public static Component back() {
        return messages.button("back").item();
    }

    /** A number without a trailing ".0". */
    public static Arg number(String placeholder, double value) {
        return Arg.text(placeholder, value == (long) value ? String.valueOf((long) value) : String.valueOf(value));
    }

    /** A text that already has section colours, which stay. Anything else in it, such as tags, is shown as it is. */
    public static Arg coloured(String placeholder, String text) {
        return Arg.component(placeholder, COLOURED.deserialize(text));
    }

    /** A name in this hex colour. */
    public static Arg name(String placeholder, String name, String hex) {
        return Arg.component(placeholder, Component.text(name, TextColor.fromHexString(hex)));
    }

    /** {@link #name} in a menu title: white, which is hard to read there, becomes the colour of the title. */
    public static Arg titleName(String placeholder, String name, String hex) {
        TextColor colour = TextColor.fromHexString(hex);
        return Arg.component(placeholder, Component.text(name, colour != null && colour.value() == WHITE ? null : colour));
    }

    private static <T> T read(String key, Function<Message, T> part, T fallback, Arg... args) {
        try {
            return part.apply(messages.get(key, MessageType.INFO, args));
        } catch (RuntimeException failed) {
            warn(key, failed);
            return fallback;
        }
    }

    private static void warn(String key, Throwable failed) {
        LOGGER.log(Level.WARNING, "Could not show message '" + key + "'", failed);
    }
}
