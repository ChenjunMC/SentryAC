package com.sentryac.gui;

import com.sentryac.Settings;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 反作弊图形配置界面的容器，保存当前页面与每个槽位的点击动作。
 */
public final class SentryGui implements InventoryHolder {

    public enum Page { MAIN, CHECKS, CHECK_DETAIL, ADAPTATIONS, GRACE, PUNISH, WORLDS }

    private final Inventory inventory;
    private final Page page;
    private final String checkKey;
    private final Map<Integer, BiConsumer<Player, ClickType>> actions = new HashMap<>();

    public SentryGui(Page page, String checkKey, int size, String title) {
        this.page = page;
        this.checkKey = checkKey;
        this.inventory = Bukkit.createInventory(this, size, Settings.color(title));
    }

    public Page page() { return page; }
    public String checkKey() { return checkKey; }

    public void set(int slot, ItemStack item, BiConsumer<Player, ClickType> action) {
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    public BiConsumer<Player, ClickType> action(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
