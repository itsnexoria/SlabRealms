package net.slabrealms;

import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static net.slabrealms.SlabRealms.*;

/** A command rather than a join reward, so AuthMe login is required first. */
final class Daily implements CommandExecutor {
    private final SlabRealms plugin;

    Daily(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p) || plugin.blocked(p)) return true;
        var cfg = plugin.getConfig();
        LocalDate today = LocalDate.now();
        String path = "daily." + p.getUniqueId();
        String last = plugin.data.getString(path + ".last", "");
        String ipPath = "daily-ips." + today;
        String ip = p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
        List<String> ips = new ArrayList<>(plugin.data.getStringList(ipPath));
        if (last.equals(today.toString()) || (cfg.getBoolean("daily.one-per-ip") && ips.contains(ip))) {
            msg(p, "daily-done");
        } else if (p.getStatistic(Statistic.PLAY_ONE_MINUTE) < cfg.getDouble("daily.min-playtime-hours") * 72000) {
            msg(p, "daily-playtime");
        } else {
            int day = last.equals(today.minusDays(1).toString()) ? plugin.data.getInt(path + ".streak") + 1 : 1;
            double reward = cfg.getDouble("daily.base")
                    + cfg.getDouble("daily.per-day") * (Math.min(day, cfg.getInt("daily.max-days")) - 1);
            if (!plugin.eco.depositPlayer(p, reward).transactionSuccess()) return true;
            plugin.ledger("server-paid", reward);
            ips.add(ip);
            plugin.data.set("daily-ips", null); // only today's addresses are kept
            plugin.data.set(ipPath, ips);
            plugin.data.set(path + ".last", today.toString());
            plugin.data.set(path + ".streak", day);
            plugin.save();
            msg(p, "daily-claimed", "day", day, "amount", plugin.eco.format(reward));
            plugin.effect(p, true, null);
        }
        return true;
    }
}
