package net.slabrealms;

import dev.aurelium.auraskills.api.event.skill.XpGainEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

final class XpBoost implements Listener {
    private final SlabRealms plugin;

    XpBoost(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onXp(XpGainEvent e) {
        e.setAmount(e.getAmount() * Boosts.multiplier(plugin, "xp"));
    }
}
