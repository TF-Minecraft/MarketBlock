package net.tfminecraft.marketblock.inventory;

import java.security.Permissions;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.marketblock.Cache;
import net.tfminecraft.marketblock.MarketBlock;
import net.tfminecraft.marketblock.Texts;
import net.tfminecraft.marketblock.inventory.holder.MBGUI;
import net.tfminecraft.marketblock.inventory.holder.MBHolder;
import net.tfminecraft.marketblock.loader.CategoryLoader;
import net.tfminecraft.marketblock.trade.Category;

public class CategoryView {
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void categoryView(Inventory inv, Player p) {
        boolean open = false;
        if(inv == null) {
            inv = MarketBlock.plugin.getServer().createInventory(new MBHolder(MBGUI.CATEGORY, "none"), 54, Texts.title("category.title"));
            open = true;
        }
        inv.clear();
        List<Category> categories = CategoryLoader.getAsList();
		for(int i = 0; i < Cache.slots.size() && i < categories.size(); i++) {
            int slot = Cache.slots.get(i);
            Category cat = categories.get(i);
            inv.setItem(slot, createCategoryItem(cat));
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
		if(open) p.openInventory(inv);
	}

    public ItemStack createCategoryItem(Category cat) {
        ItemStack i = cat.getItem();
        ItemMeta m = i.getItemMeta();
        m.displayName(Texts.item("category.name", Texts.coloured("category", cat.getName())));
        List<Component> lore = new ArrayList<>(Texts.lore("category.lore", Arg.text("count", cat.getTrades().size())));
        lore.addAll(Texts.click("category.click"));
        m.lore(lore);
        NamespacedKey key = new NamespacedKey(MarketBlock.plugin, "category_id");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, cat.getId());
        i.setItemMeta(m);
        return i;
    }
}
