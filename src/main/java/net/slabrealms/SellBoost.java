package net.slabrealms;

import me.gypopo.economyshopgui.api.events.PreTransactionEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

final class SellBoost implements Listener {
    private final SlabRealms plugin;

    SellBoost(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSell(PreTransactionEvent e) {
        double multiplier = Boosts.multiplier(plugin, "sell");
        if (multiplier <= 1 || !e.getTransactionType().name().contains("SELL")) return;
        // multi-item sales only expose the price map, single sales only the price
        if (e.getPrices().isEmpty()) e.setPrice(e.getPrice() * multiplier);
        else e.getPrices().replaceAll((type, price) -> price * multiplier);
    }
}
