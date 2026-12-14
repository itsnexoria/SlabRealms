package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import static net.slabrealms.SlabRealms.ui;

final class Menu implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    static Bedrock bedrock;
    final String title;
    final Map<Integer, String> alternates = new HashMap<>();
    /** Called when the player clicks an item in their own inventory. */
    Consumer<ItemStack> onOwnItem;

    Menu(String title) {
        this.title = title;
        inv = Bukkit.createInventory(this, 54, title);
    }

    void show(Player p) {
        if (bedrock == null || !bedrock.send(p, this)) p.openInventory(inv);
    }

    Map<Integer, Consumer<ClickType>> actions() {
        return actions;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    void set(int slot, ItemStack item, Consumer<ClickType> action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    <T> void pages(Player p, List<T> all, int page, IntConsumer go, BiConsumer<Integer, T> draw) {
        int current = Math.max(0, Math.min(page, (all.size() - 1) / 45));
        for (int i = current * 45, slot = 0; i < all.size() && slot < 45; i++, slot++) draw.accept(slot, all.get(i));
        set(45, icon(Material.ARROW, ui("gui-previous")), c -> go.accept(current - 1));
        set(53, icon(Material.ARROW, ui("gui-next")), c -> go.accept(current + 1));
    }

    static ItemStack icon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        i.setItemMeta(meta);
        return i;
    }

    static ItemStack head(OfflinePlayer owner, String name, String... lore) {
        ItemStack i = icon(Material.PLAYER_HEAD, name, lore);
        SkullMeta meta = (SkullMeta) i.getItemMeta();
        meta.setOwningPlayer(owner);
        i.setItemMeta(meta);
        return i;
    }

    static void confirm(Player p, String title, ItemStack info, Runnable yes) {
        Menu menu = new Menu(title);
        menu.set(22, info, null);
        menu.set(29, icon(Material.LIME_CONCRETE, ui("gui-confirm")), c -> {
            p.closeInventory();
            yes.run();
        });
        menu.set(33, icon(Material.RED_CONCRETE, ui("gui-cancel")), c -> p.closeInventory());
        menu.show(p);
    }

    static final class Clicks implements Listener {
        private final SlabRealms plugin;

        Clicks(SlabRealms plugin) {
            this.plugin = plugin;
        }

        @EventHandler
        public void onClick(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p)) return;
            ClickType click = e.getClick();
            if (click != ClickType.LEFT && click != ClickType.RIGHT) return;
            int slot = e.getRawSlot();
            ItemStack item = e.getCurrentItem();
            Runnable run;
            if (menu.actions.containsKey(slot)) run = () -> menu.actions.get(slot).accept(click);
            else if (slot >= 54 && menu.onOwnItem != null && item != null && !item.getType().isAir()) {
                ItemStack copy = item.clone();
                run = () -> menu.onOwnItem.accept(copy);
            } else return;
            // inventories must not be changed inside the click event; the holder check stops double clicks
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.getOpenInventory().getTopInventory().getHolder() == menu) run.run();
            });
        }

        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
        }
    }
}
