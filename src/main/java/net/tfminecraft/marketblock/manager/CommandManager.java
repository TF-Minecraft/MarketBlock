package net.tfminecraft.marketblock.manager;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import net.tfminecraft.marketblock.MarketBlock;
import net.tfminecraft.marketblock.Texts;
import net.tfminecraft.marketblock.database.TradeDatabase;
import net.tfminecraft.marketblock.loader.TradeLoader;
import net.tfminecraft.marketblock.manager.commands.ConversationManager;
import net.tfminecraft.marketblock.manager.commands.MarketblockConversation;
import net.tfminecraft.marketblock.trade.Trade;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.SharedText;

public class CommandManager implements CommandExecutor {

    public static final String ADMIN_PERMISSION = "marketblock.admin";

    public String cmd1 = "marketblock";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase(cmd1)) return true;

        // plugin.yml also guards the command, but every subcommand here edits live trades.
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            Texts.send(sender, SharedText.NO_PERMISSION);
            return true;
        }

        if (args.length == 0) {
            Texts.send(sender, "command.usage");
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if(sender instanceof Player) {
                JavaPlugin.getPlugin(MarketBlock.class).reload((Player) sender);
            } else {
                JavaPlugin.getPlugin(MarketBlock.class).reload();
            }
            return true;
        }

        if (!(sender instanceof Player)) {
            Texts.send(sender, SharedText.PLAYERS_ONLY);
            return true;
        }

        Player player = (Player) sender;

        if (args[0].equalsIgnoreCase("add")) {
            ItemStack item = player.getInventory().getItemInMainHand();
            if (item == null || item.getType().isAir()) {
                Texts.send(player, "command.hold-item");
                return true;
            }

            MarketblockConversation convo = new MarketblockConversation(player, item);
            ConversationManager.startConversation(player, convo);
            Texts.send(player, "create.ask-id");
            return true;
        }

        if (args[0].equalsIgnoreCase("delete")) {
            if (args.length < 2) {
                Texts.send(player, "command.delete-id-needed");
                return true;
            }

            String id = args[1];
            Trade trade = TradeLoader.getTradeById(id);
            if (trade == null) {
                Texts.send(player, "command.unknown-id", Arg.text("id", id));
                return true;
            }
            trade.getCategory().removeTrade(trade);
            TradeDatabase.deleteTrade(trade);
            TradeLoader.getTrades().remove(id);

            Texts.send(player, "command.deleted", Arg.text("id", id));
            return true;
        }

        if (args[0].equalsIgnoreCase("reset")) {
            if (args.length < 2) {
                Texts.send(player, "command.reset-id-needed");
                return true;
            }

            String id = args[1];
            Trade trade = TradeLoader.getTradeById(id);
            if (trade == null) {
                Texts.send(player, "command.unknown-id", Arg.text("id", id));
                return true;
            }
            trade.resetDemand();

            Texts.send(player, "command.reset-done", Arg.text("id", id));
            return true;
        }

        if (args[0].equalsIgnoreCase("resetall")) {
            int amount = 0;
            for(Trade trade : TradeLoader.getTrades().values()) {
                trade.resetDemand();
                amount++;
            }
            Texts.send(player, "command.reset-all", Arg.text("count", amount));
            return true;
        }

        return false;
    }
}
