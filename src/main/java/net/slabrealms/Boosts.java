package net.slabrealms;

import static net.slabrealms.SlabRealms.*;

/** Server-wide timed multipliers: "xp", "sell" and "drop". */
final class Boosts {
    private final SlabRealms plugin;

    Boosts(SlabRealms plugin) {
        this.plugin = plugin;
    }

    /** Overlapping boosts don't multiply: the higher multiplier and later end win. */
    static void start(SlabRealms plugin, String type, double multiplier, double minutes) {
        if (minutes <= 0) return;
        String path = "boost." + type;
        double best = Math.max(multiplier, multiplier(plugin, type));
        long ends = Math.max(plugin.data.getLong(path + ".ends"), expiry(minutes / 60));
        plugin.data.set(path + ".multiplier", best);
        plugin.data.set(path + ".ends", ends);
        broadcast("boost-active", "type", type, "multiplier", best, "minutes", Math.round((ends - System.currentTimeMillis()) / 60000.0));
    }

    static double multiplier(SlabRealms plugin, String type) {
        String path = "boost." + type;
        return plugin.data.getLong(path + ".ends") > System.currentTimeMillis() ? plugin.data.getDouble(path + ".multiplier", 1) : 1;
    }

    void checkEnd() {
        for (String type : new String[]{"xp", "sell", "drop"}) {
            long ends = plugin.data.getLong("boost." + type + ".ends");
            if (ends == 0 || ends > System.currentTimeMillis()) continue;
            plugin.data.set("boost." + type, null);
            plugin.save();
            broadcast("boost-over", "type", type);
        }
    }
}
