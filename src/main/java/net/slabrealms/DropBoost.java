package net.slabrealms;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class DropBoost implements Listener {
    private final SlabRealms plugin;

    DropBoost(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent e) {
        double multiplier = Boosts.multiplier(plugin, "drop");
        if (multiplier <= 1 || e.getEntity() instanceof Player || e.getEntity().getKiller() == null
                || e.getEntity().getEntitySpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER) return;
        List<String> allowed = plugin.getConfig().getStringList("drop-boost-items");
        List<ItemStack> extra = new ArrayList<>();
        for (ItemStack drop : e.getDrops()) {
            if (!allowed.contains(drop.getType().name()) || drop.hasItemMeta()) continue;
            double bonus = drop.getAmount() * (multiplier - 1);
            int n = (int) bonus + (ThreadLocalRandom.current().nextDouble() < bonus % 1 ? 1 : 0);
            if (n <= 0) continue;
            ItemStack copy = drop.clone();
            copy.setAmount(Math.min(n, copy.getMaxStackSize()));
            extra.add(copy);
        }
        e.getDrops().addAll(extra);
    }
}
