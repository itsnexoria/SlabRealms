package net.slabrealms;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.LocalDate;

final class Dashboard {
    private final SlabRealms plugin;
    private final Bounties bounties;

    Dashboard(SlabRealms plugin, Bounties bounties) {
        this.plugin = plugin;
        this.bounties = bounties;
    }

    private String sum(String key, int days) {
        double total = 0;
        for (int i = 0; i < days; i++) total += plugin.data.getDouble("ledger." + LocalDate.now().minusDays(i) + "." + key);
        return plugin.eco.format(total);
    }

    private String[] flows(int days) {
        return new String[]{"§cTax removed: " + sum("tax", days), "§cMoney donated: " + sum("donations", days),
                "§aPaid by server: " + sum("server-paid", days)};
    }

    private String[] escrow() {
        double bounty = plugin.keys("bounties").stream().mapToDouble(bounties::total).sum();
        double contract = 0;
        for (String id : plugin.keys("contracts")) {
            String path = "contracts." + id;
            contract += plugin.data.getDouble(path + ".reward")
                    + plugin.data.getDouble(path + ".base-reward") * Math.max(0, plugin.data.getInt(path + ".repeats", 1) - 1);
        }
        return new String[]{"§eBounties: " + plugin.eco.format(bounty), "§eContracts: " + plugin.eco.format(contract),
                "§7Open contracts: " + plugin.keys("contracts").size()};
    }

    /** Admin only, so its labels are not configurable. Top rewards paid by command are not counted. */
    void show(CommandSender to) {
        if (!(to instanceof Player p)) {
            for (int days : new int[]{1, 7, 30}) to.sendMessage(days + "d: " + String.join(", ", flows(days)));
            to.sendMessage(String.join(", ", escrow()));
            return;
        }
        Menu menu = new Menu("Economy dashboard");
        menu.set(19, Menu.icon(Material.SUNFLOWER, "§6Today", flows(1)), null);
        menu.set(21, Menu.icon(Material.CLOCK, "§6Last 7 days", flows(7)), null);
        menu.set(23, Menu.icon(Material.BOOK, "§6Last 30 days", flows(30)), null);
        menu.set(25, Menu.icon(Material.CHEST, "§6Held in escrow", escrow()), null);
        menu.set(49, Menu.icon(Material.BARRIER, "§cClose"), c -> p.closeInventory());
        menu.show(p);
    }
}
