package net.slabrealms;

import dev.aurelium.auraskills.api.event.skill.XpGainEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import static net.slabrealms.SlabRealms.*;

final class Boost implements Listener {
    private final SlabRealms plugin;

    Boost(SlabRealms plugin) {
        this.plugin = plugin;
    }

    /** Overlapping boosts don't multiply: the higher multiplier and later end win. */
    static void start(SlabRealms plugin, double multiplier, double minutes) {
        if (minutes <= 0 || !org.bukkit.Bukkit.getPluginManager().isPluginEnabled("AuraSkills")) return;
        boolean running = plugin.data.getLong("boost.ends") > System.currentTimeMillis();
        double best = running ? Math.max(multiplier, plugin.data.getDouble("boost.multiplier")) : multiplier;
        long ends = Math.max(plugin.data.getLong("boost.ends"), expiry(minutes / 60));
        plugin.data.set("boost.multiplier", best);
        plugin.data.set("boost.ends", ends);
        broadcast("boost-start", "multiplier", best, "minutes", Math.round((ends - System.currentTimeMillis()) / 60000.0));
    }

    void checkEnd() {
        long ends = plugin.data.getLong("boost.ends");
        if (ends == 0 || ends > System.currentTimeMillis()) return;
        plugin.data.set("boost", null);
        plugin.save();
        broadcast("boost-end");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onXp(XpGainEvent e) {
        if (plugin.data.getLong("boost.ends") > System.currentTimeMillis())
            e.setAmount(e.getAmount() * plugin.data.getDouble("boost.multiplier", 1));
    }
}
