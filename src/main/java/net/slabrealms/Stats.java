package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

import static net.slabrealms.SlabRealms.*;

/** Boards are "hunters" and "donors"; each has an all-time and a current-period score. */
final class Stats {
    private final SlabRealms plugin;

    Stats(SlabRealms plugin) {
        this.plugin = plugin;
    }

    /** The caller saves. */
    void add(String board, Player p, double value) {
        plugin.data.set("names." + p.getUniqueId(), p.getName());
        for (String scope : new String[]{"total.", "period."}) {
            String path = scope + board + "." + p.getUniqueId();
            plugin.data.set(path, plugin.data.getDouble(path) + value);
        }
    }

    List<String> top(String path) {
        List<String> ids = new ArrayList<>(plugin.keys(path));
        ids.sort((x, y) -> Double.compare(plugin.data.getDouble(path + "." + y), plugin.data.getDouble(path + "." + x)));
        return ids;
    }

    String name(String id) {
        return plugin.data.getString("names." + id, "?");
    }

    void show(CommandSender to, String board) {
        for (String scope : new String[]{"period", "total"}) {
            String path = scope + "." + board;
            List<String> ids = top(path);
            msg(to, scope.equals("period") ? "top-header-period" : "top-header-total", "board", board);
            if (ids.isEmpty()) msg(to, "top-empty");
            for (int i = 0; i < Math.min(5, ids.size()); i++)
                msg(to, "top-line", "rank", i + 1, "player", name(ids.get(i)), "score", Math.round(plugin.data.getDouble(path + "." + ids.get(i))));
        }
    }

    void payTop() {
        long ends = plugin.data.getLong("period-ends");
        if (ends > System.currentTimeMillis()) return;
        List<String> commands = new ArrayList<>();
        if (ends > 0) {
            for (String board : new String[]{"hunters", "donors"}) {
                List<String> ids = top("period." + board);
                if (ids.isEmpty()) continue;
                String winner = name(ids.get(0));
                String type = board.substring(0, board.length() - 1);
                broadcast("top-winner", "player", winner, "type", type);
                for (String c : plugin.getConfig().getStringList("top-rewards." + type))
                    commands.add(c.replace("%player%", winner));
            }
        }
        plugin.data.set("period", null);
        plugin.data.set("period-ends", expiry(Math.max(1, plugin.getConfig().getDouble("top-rewards.period-days")) * 24));
        plugin.save(); // reset before paying so a crash can't pay twice
        commands.forEach(c -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
    }
}
