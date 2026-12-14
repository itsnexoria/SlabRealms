package net.slabrealms;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Papi extends PlaceholderExpansion {
    private final SlabRealms plugin;
    // placeholders can be requested off the main thread, so they only read this snapshot
    private volatile Map<String, String> cache = Map.of();

    Papi(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "slabrealms";
    }

    @Override
    public String getAuthor() {
        return "SlabRealms";
    }

    @Override
    public String getVersion() {
        return "1.5.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer p, String key) {
        Map<String, String> now = cache;
        String global = now.get(key);
        if (global != null) return global;
        String own = p == null ? null : now.get(p.getUniqueId() + ":" + key);
        if (own != null) return own;
        if (key.startsWith("top") && key.contains("_name_")) return "-";
        return key.equals("bounty") || key.startsWith("hunter_") || key.startsWith("donor_") || key.startsWith("top") ? "0" : null;
    }

    void refresh() {
        Map<String, String> m = new HashMap<>();
        for (String board : new String[]{"hunter", "donor"}) {
            for (String scope : new String[]{"total", "period"}) {
                String path = scope + "." + board + "s";
                List<String> ids = plugin.stats.top(path);
                String prefix = "top" + board + (scope.equals("period") ? "_period" : "");
                for (int i = 0; i < ids.size(); i++) {
                    String value = String.valueOf(Math.round(plugin.data.getDouble(path + "." + ids.get(i))));
                    m.put(ids.get(i) + ":" + board + "_" + scope, value);
                    if (i < 10) {
                        m.put(prefix + "_name_" + (i + 1), plugin.stats.name(ids.get(i)));
                        m.put(prefix + "_value_" + (i + 1), value);
                    }
                }
            }
        }
        for (String id : plugin.keys("bounties")) {
            double sum = 0;
            for (String by : plugin.keys("bounties." + id + ".by"))
                sum += plugin.data.getDouble("bounties." + id + ".by." + by + ".amount");
            m.put(id + ":bounty", String.valueOf(Math.round(sum)));
        }
        m.put("contracts_open", String.valueOf(plugin.keys("contracts").size()));
        var goals = plugin.getConfig().getConfigurationSection("goals");
        if (goals != null) for (String id : goals.getKeys(false)) {
            double now = plugin.data.getDouble("goals." + id), target = goals.getDouble(id + ".target");
            m.put("goal_" + id + "_progress", String.valueOf(Math.round(now)));
            m.put("goal_" + id + "_target", String.valueOf(Math.round(target)));
            m.put("goal_" + id + "_percent", String.valueOf((int) (now / target * 100)));
        }
        cache = m;
    }
}
