package net.tfminecraft.marketblock.manager.commands;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.marketblock.MarketBlock;
import net.tfminecraft.marketblock.Texts;
import net.tfminecraft.marketblock.loader.CategoryLoader;
import net.tfminecraft.marketblock.loader.TradeLoader;
import net.tfminecraft.marketblock.manager.CommandManager;
import net.tfminecraft.marketblock.trade.Category;
import net.tfminecraft.marketblock.trade.Trade;
import net.tfminecraft.tlibs.feedback.Arg;

public class ChatListener implements Listener {

    // Retain Bukkit chat-event ordering and String message semantics for existing integrations.
    @SuppressWarnings("deprecation")
    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        MarketblockConversation convo = ConversationManager.getConversation(player);

        if (convo == null) return;

        answerIfCurrent(event, player, convo);
    }

    /**
     * One answer at a time per conversation. A late message for a conversation that has already
     * been cancelled, finished or replaced is not an answer, so it goes to chat as normal.
     */
    @SuppressWarnings("deprecation")
    void answerIfCurrent(AsyncPlayerChatEvent event, Player player, MarketblockConversation convo) {
        String message = event.getMessage();
        synchronized (convo) {
            if (ConversationManager.getConversation(player) != convo) return;
            // Permission may have been removed since /marketblock add; let the message reach chat.
            if (!player.hasPermission(CommandManager.ADMIN_PERMISSION)) {
                ConversationManager.finishConversation(player, convo);
                return;
            }
            event.setCancelled(true);
            if (TradeInput.isCancel(message)) {
                if (ConversationManager.finishConversation(player, convo)) {
                    Texts.send(player, "create.cancelled");
                }
                return;
            }
            answer(player, convo, message);
        }
    }

    private void answer(Player player, MarketblockConversation convo, String message) {
        switch (convo.getStep()) {
            case 0 -> {
                // IDs are one YAML path segment and one /marketblock command argument.
                String id = message.strip();
                if (id.isEmpty() || id.contains(".") || id.chars().anyMatch(Character::isWhitespace)) {
                    Texts.send(player, "create.bad-id");
                    return;
                }
                if (TradeLoader.getTradeById(id) != null) {
                    Texts.send(player, "create.id-taken");
                    return;
                }
                convo.setId(id);
                Texts.send(player, "create.set-id", Arg.text("value", id));
                convo.nextStep();
                Texts.send(player, "create.ask-demand-limit");
            }
            case 1 -> {
                Double demandLimit = TradeInput.demandLimit(message);
                if (demandLimit == null) {
                    Texts.send(player, "create.bad-demand-limit");
                    return;
                }
                convo.setDemandLimit(demandLimit);
                Texts.send(player, "create.set-demand-limit", Arg.text("value", demandLimit));
                convo.nextStep();
                Texts.send(player, "create.ask-group");
            }
            case 2 -> {
                try {
                    int group = Integer.parseInt(message);
                    convo.setGroup(group);
                    Texts.send(player, "create.set-group", Arg.text("value", group));
                    convo.nextStep();
                    Texts.send(player, "create.ask-price-change");
                } catch (NumberFormatException e) {
                    Texts.send(player, "create.bad-group");
                }
            }
            case 3 -> {
                Double priceChange = TradeInput.priceChange(message);
                if (priceChange == null) {
                    Texts.send(player, "create.bad-price-change");
                    return;
                }
                convo.setPriceChange(priceChange);
                Texts.send(player, "create.set-price-change", Arg.text("value", priceChange));
                convo.nextStep();
                Texts.send(player, "create.ask-resting-price");
            }
            case 4 -> {
                Double restingPrice = TradeInput.restingPrice(message);
                if (restingPrice == null) {
                    Texts.send(player, "create.bad-resting-price");
                    return;
                }
                convo.setRestingPrice(restingPrice);
                Texts.send(player, "create.set-resting-price", Arg.text("value", restingPrice));
                convo.nextStep();
                Texts.send(player, "create.ask-category");
            }
            case 5 -> {
                // Done! Claim the conversation first, so a quit that got there first stops the save.
                if (!ConversationManager.finishConversation(player, convo)) return;
                // Chat arrives on an async thread; trades and trades.yml belong to the main thread.
                Bukkit.getScheduler().runTask(MarketBlock.plugin, () -> {
                    if (!saveTrade(player, convo, message)) return;
                    Texts.send(player, "create.done");
                });
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ConversationManager.endConversation(event.getPlayer());
    }

    private boolean saveTrade(Player p, MarketblockConversation convo, String categoryId) {
        // The final answer and this queued task may straddle a permission change.
        if (!p.hasPermission(CommandManager.ADMIN_PERMISSION)) {
            Texts.send(p, "create.no-permission");
            return false;
        }
        String path = TLibs.getItemAPI().getChecker().getAsStringPath(convo.getItem());
        if(path == null) {
            Texts.send(p, "create.bad-item");
            return false;
        }
        if(TradeLoader.getTradeById(convo.getId()) != null) {
            Texts.send(p, "create.id-taken");
            return false;
        }
        // Resolve after scheduling so a category reload cannot leave a trade on an obsolete object.
        Category cat = CategoryLoader.getByString(categoryId);
        if (cat == null) {
            cat = new Category();
            CategoryLoader.categories.put(cat.getId(), cat);
        }
        if (cat.getId().equalsIgnoreCase("unknown")) {
            Texts.send(p, "create.default-category");
        }
        convo.setCategory(cat);
        Texts.send(p, "create.set-category", Arg.text("value", cat.getId()));
        TradeLoader.add(new Trade(convo));
        return true;
    }
}
