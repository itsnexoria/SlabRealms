package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import static net.slabrealms.SlabRealms.*;

final class Prompt implements Listener {
    private record Request(Consumer<String> then, long expires) {}

    private final SlabRealms plugin;
    private final Map<UUID, Request> waiting = new ConcurrentHashMap<>();

    Prompt(SlabRealms plugin) {
        this.plugin = plugin;
    }

    void number(Player p, DoubleConsumer then) {
        ask(p, "type-value", text -> {
            double value = money(text.replace(",", ""));
            if (value > 0) then.accept(value);
            else msg(p, "invalid-amount");
        });
    }

    void text(Player p, Consumer<String> then) {
        ask(p, "type-text", then);
    }

    private void ask(Player p, String key, Consumer<String> then) {
        p.closeInventory();
        waiting.put(p.getUniqueId(), new Request(then, System.currentTimeMillis() + 30_000));
        msg(p, key);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Request r = waiting.remove(e.getPlayer().getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String text = e.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel")) msg(p, "input-cancelled");
            else r.then().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        waiting.remove(e.getPlayer().getUniqueId());
    }
}
