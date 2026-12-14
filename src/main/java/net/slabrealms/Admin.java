package net.slabrealms;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import static net.slabrealms.SlabRealms.*;

final class Admin implements CommandExecutor {
    private final SlabRealms plugin;
    private final Bounties bounties;
    private final Contracts contracts;

    Admin(SlabRealms plugin, Bounties bounties, Contracts contracts) {
        this.plugin = plugin;
        this.bounties = bounties;
        this.contracts = contracts;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("slabrealms.admin")) return true;
        String action = String.join(" ", a).toLowerCase();
        boolean ok;
        if (action.equals("reload")) {
            plugin.reloadConfig();
            plugin.updateConfig();
            plugin.loadMessages();
            ok = true;
        } else if (action.equals("economy")) {
            new Dashboard(plugin, bounties).show(sender);
            return true;
        } else if (action.equals("rotate")) {
            plugin.goals.rotate(true);
            ok = true;
        } else if (a.length == 3 && action.startsWith("bounty remove ")) {
            ok = bounties.remove(a[2]);
        } else if (a.length == 3 && action.startsWith("contract remove ")) {
            ok = contracts.remove(a[2]);
        } else if (a.length == 3 && action.startsWith("contract pay ")) {
            ok = plugin.jobs.pay(a[2]);
        } else if (a.length == 3 && action.startsWith("goal reset ")) {
            ok = plugin.goals.reset(a[2]);
        } else {
            msg(sender, "admin-usage");
            return true;
        }
        msg(sender, ok ? "admin-done" : "admin-notfound");
        if (ok) plugin.getLogger().info(sender.getName() + " ran /slabrealms " + action);
        return true;
    }
}
