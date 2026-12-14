package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static net.slabrealms.SlabRealms.*;

/** Shows any Menu as a Bedrock button list. */
final class FloodgateForms implements Bedrock {
    private final SlabRealms plugin;

    FloodgateForms(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean send(Player p, Menu menu) {
        if (!FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId())) return false;
        SimpleForm.Builder form = SimpleForm.builder().title(menu.title);
        List<Runnable> buttons = new ArrayList<>();
        StringBuilder content = new StringBuilder();
        for (int slot = 0; slot < 54; slot++) {
            ItemStack item = menu.getInventory().getItem(slot);
            if (item != null && !menu.actions().containsKey(slot)) content.append(describe(item)).append("\n\n");
        }
        new TreeMap<>(menu.actions()).forEach((slot, action) -> {
            form.button(describe(menu.getInventory().getItem(slot)));
            buttons.add(() -> action.accept(ClickType.LEFT));
            String other = menu.alternates.get(slot);
            if (other != null) {
                form.button(other);
                buttons.add(() -> action.accept(ClickType.RIGHT));
            }
        });
        if (menu.onOwnItem != null) {
            form.button(ui("gui-choose-item"));
            buttons.add(() -> plugin.prompt.text(p, text -> {
                Material m = Material.matchMaterial(text.replace(' ', '_'));
                if (m == null || !m.isItem() || m.isAir()) msg(p, "unknown-item");
                else menu.onOwnItem.accept(new ItemStack(m));
            }));
        }
        form.content(content.toString()).validResultHandler(response -> {
            int clicked = response.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) buttons.get(clicked).run();
            });
        });
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build());
        return true;
    }

    private String describe(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        String text = meta.getDisplayName();
        if (meta.getLore() != null) text += "\n" + String.join(" | ", meta.getLore());
        return text;
    }
}
