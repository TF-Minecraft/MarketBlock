package net.tfminecraft.marketblock.inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.marketblock.Cache;
import net.tfminecraft.marketblock.MarketBlock;
import net.tfminecraft.marketblock.Texts;
import net.tfminecraft.marketblock.inventory.holder.MBGUI;
import net.tfminecraft.marketblock.inventory.holder.MBHolder;
import net.tfminecraft.marketblock.trade.Category;
import net.tfminecraft.marketblock.trade.Trade;
import net.tfminecraft.marketblock.util.DemandFormatter;
import net.tfminecraft.marketblock.util.PriceCalculator;

public class TradeView {
    private static final long REBUILD_NANOS = 10_000_000_000L;

    private record Values(String item, String colour, double amount, double demand, double price,
            int fresh, int stale, int rotten) {
    }

    private record Shown(Values values, long built, Component name, List<Component> lore) {
    }

    private final Map<Trade, Shown> texts = new WeakHashMap<>();
    LongSupplier clock = System::nanoTime;

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void tradeView(Inventory inv, Player p, Category cat) {
        boolean open = false;
        if(inv == null) {
            inv = MarketBlock.plugin.getServer().createInventory(new MBHolder(MBGUI.TRADE, cat.getId()), 54,
                    Texts.title("trade.title", Texts.titleName("category", cat.getPlainName(), cat.getColorHex())));
            open = true;
        }
        inv.clear();
        List<Trade> trades = new ArrayList<>(cat.getTrades());
        trades.sort(Comparator.comparingInt(Trade::getGroup));
		for(int i = 0; i < Cache.slots.size() && i < trades.size(); i++) {
            int slot = Cache.slots.get(i);
            Trade trade = trades.get(i);
            inv.setItem(slot, createTradeItem(trade, cat));
        }
		int slotn = 0;
		while(slotn < inv.getSize()) {
			if(inv.getItem(slotn) == null) {
				ItemStack fill = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
				ItemMeta fm = fill.getItemMeta();
				fm.setDisplayName("§8 ");
				fill.setItemMeta(fm);
				inv.setItem(slotn, fill);
			}
			slotn++;
		}
        inv.setItem(53, getBackButton());
		if(open) p.openInventory(inv);
	}

    private ItemStack createTradeItem(Trade trade, Category cat) {
        ItemStack i = trade.getIconItem();
        ItemMeta m = i == null ? null : i.getItemMeta();
        if (m == null) {
            i = new ItemStack(Material.GRAY_DYE, 1);
            m = i.getItemMeta();
        }
        Shown shown = shown(trade, cat, getPlainName(i));
        m.displayName(shown.name());
        m.lore(shown.lore());
        NamespacedKey key = new NamespacedKey(MarketBlock.plugin, "trade_id");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, trade.getId());
        i.setItemMeta(m);
        return i;
    }

    /**
     * The texts of a trade. Every open menu is drawn again after each sale, so they are only built when a value in
     * them changed, and every 10 seconds for a wording changed with /tlibs messages reload.
     */
    private Shown shown(Trade trade, Category cat, String item) {
        Values values = new Values(item, cat.getColorHex(), trade.getAmount(), trade.getDemand(),
                PriceCalculator.calculatePrice(trade), Cache.freshnessPercent("fresh"),
                Cache.freshnessPercent("stale"), Cache.freshnessPercent("rotten"));
        long now = clock.getAsLong();
        Shown old = texts.get(trade);
        if (old != null && old.values().equals(values) && now - old.built() < REBUILD_NANOS) return old;

        List<Component> lore = new ArrayList<>(Texts.lore("trade.lore",
                Texts.coloured("demand", DemandFormatter.getDemandBar(values.demand(), trade.getDemandLimit())),
                Texts.number("price", values.price())));
        String match = trade.getItemString();
        if (match != null && match.regionMatches(true, 0, "c.", 0, 2)) {
            lore.addAll(Texts.lore("trade.freshness", Arg.text("fresh", values.fresh()),
                    Arg.text("stale", values.stale()), Arg.text("rotten", values.rotten())));
        }
        lore.add(Component.text(" "));
        lore.addAll(Texts.click("trade.click"));
        Shown shown = new Shown(values, now, Texts.item("trade.name", Texts.name("item", item, values.colour()),
                Texts.number("amount", values.amount())), lore);
        texts.put(trade, shown);
        return shown;
    }

    private ItemStack getBackButton() {
        ItemStack i = new ItemStack(Material.BARRIER, 1);
        ItemMeta m = i.getItemMeta();
        m.displayName(Texts.back());
        i.setItemMeta(m);
        return i;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private String getPlainName(ItemStack item) {
        ItemMeta m = item.getItemMeta();
        if (m.hasDisplayName()) {
            return ChatColor.stripColor(m.getDisplayName());
        }
        return StringFormatter.getVanillaName(item.getType());
    }
}
