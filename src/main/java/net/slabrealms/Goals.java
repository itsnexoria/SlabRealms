package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.util.ArrayList;
import java.util.List;

import static net.slabrealms.SlabRealms.*;

final class Goals implements CommandExecutor, Listener {
    private final SlabRealms plugin;

    Goals(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) return true;
        if (a.length == 0) open(p, 0);
        else if (a.length == 3 && a[0].equalsIgnoreCase("donate")) confirm(p, a[1], money(a[2]));
        else if (a.length == 1 && a[0].equalsIgnoreCase("top")) plugin.stats.show(p, "donors");
        else msg(p, "goal-usage");
        return true;
    }

    private ConfigurationSection goal(String id) {
        return plugin.getConfig().getConfigurationSection("goals." + id);
    }

    private static Material icon(String type) {
        Material m = Material.matchMaterial(type);
        return m == null ? Material.GOLD_BLOCK : m;
    }

    private String[] progress(String id) {
        double now = plugin.data.getDouble("goals." + id), target = goal(id).getDouble("target");
        int filled = (int) Math.max(0, Math.min(20, now / target * 20));
        return new String[]{"§a" + "|".repeat(filled) + "§8" + "|".repeat(20 - filled) + " §f" + (int) (now / target * 100) + "%",
                ui("gui-progress", "now", (long) now, "target", (long) target, "type", goal(id).getString("type")),
                ui(!open(id) ? "gui-completed" : automatic(id) ? "gui-automatic" : "gui-donate-click")};
    }

    private void open(Player p, int page) {
        rotate(false);
        Menu menu = new Menu(ui("gui-goals"));
        menu.pages(p, active(), page, n -> open(p, n), (slot, id) ->
                menu.set(slot, Menu.icon(icon(goal(id).getString("type", "MONEY")), ui("gui-goal", "goal", goal(id).getString("name")), progress(id)),
                        c -> amounts(p, id)));
        menu.set(49, Menu.icon(Material.DIAMOND, ui("gui-top-donors")), c -> {
            p.closeInventory();
            plugin.stats.show(p, "donors");
        });
        menu.show(p);
    }

    private List<String> all() {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("goals");
        return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false));
    }

    List<String> active() {
        if (!plugin.getConfig().getBoolean("goal-rotation.enabled")) return all();
        List<String> ids = new ArrayList<>(plugin.data.getStringList("rotation.active"));
        ids.retainAll(all());
        return ids;
    }

    private boolean open(String id) {
        return active().contains(id) && !plugin.data.getStringList("rotation.done").contains(id);
    }

    void rotate(boolean force) {
        var cfg = plugin.getConfig();
        List<String> all = all();
        if (!cfg.getBoolean("goal-rotation.enabled") || all.isEmpty()) return;
        if (!force && plugin.data.getLong("rotation.ends") > System.currentTimeMillis()) return;
        int count = Math.max(1, Math.min(all.size(), cfg.getInt("goal-rotation.active")));
        int start = plugin.data.getInt("rotation.next") % all.size();
        List<String> next = new ArrayList<>();
        for (int i = 0; i < count; i++) next.add(all.get((start + i) % all.size()));
        plugin.data.set("rotation.active", next);
        plugin.data.set("rotation.done", null);
        plugin.data.set("rotation.next", (start + count) % all.size());
        plugin.data.set("rotation.ends", expiry(Math.max(1, cfg.getDouble("goal-rotation.days")) * 24));
        plugin.save();
        broadcast("rotated");
    }

    boolean reset(String id) {
        if (!all().contains(id)) return false;
        plugin.data.set("goals." + id, null);
        plugin.data.set("tiers." + id, null);
        List<String> done = new ArrayList<>(plugin.data.getStringList("rotation.done"));
        done.remove(id);
        plugin.data.set("rotation.done", done);
        plugin.save();
        return true;
    }

    private String type(String id) {
        return goal(id).getString("type", "MONEY").toUpperCase();
    }

    private boolean automatic(String id) {
        return List.of("MOB_KILL", "FISH", "PLAYTIME").contains(type(id));
    }

    /** Progress from playing; saved by the minute tick. */
    void play(Player p, String kind, String entity) {
        if (!plugin.allowed(p)) return;
        for (String id : active()) {
            if (!open(id) || !type(id).equals(kind)) continue;
            String wanted = goal(id).getString("entity", "ANY");
            if (entity != null && !wanted.equalsIgnoreCase("ANY") && !wanted.equalsIgnoreCase(entity)) continue;
            advance(p, id, 1);
        }
    }

    void playtime() {
        Bukkit.getOnlinePlayers().forEach(p -> play(p, "PLAYTIME", null));
    }

    private void advance(Player p, String id, double amount) {
        ConfigurationSection g = goal(id);
        double target = g.getDouble("target");
        double progress = plugin.data.getDouble("goals." + id) + amount;
        boolean done = progress >= target - 0.001;
        plugin.data.set("goals." + id, done ? 0 : progress); // goals restart once completed
        plugin.stats.add("donors", p, amount * g.getDouble("points", 1));
        plugin.dirty = true;
        List<String> commands = new ArrayList<>();
        List<String> paid = new ArrayList<>(plugin.data.getStringList("tiers." + id));
        ConfigurationSection tiers = g.getConfigurationSection("tiers");
        if (tiers != null) for (String percent : tiers.getKeys(false)) {
            if (paid.contains(percent) || progress < target * Double.parseDouble(percent) / 100) continue;
            paid.add(percent);
            broadcast("goal-tier", "goal", g.getString("name"), "percent", percent);
            commands.addAll(tiers.getStringList(percent));
        }
        plugin.data.set("tiers." + id, done ? null : paid);
        if (done) {
            if (plugin.getConfig().getBoolean("goal-rotation.enabled")) {
                List<String> finished = new ArrayList<>(plugin.data.getStringList("rotation.done"));
                finished.add(id);
                plugin.data.set("rotation.done", finished);
            }
            broadcast("goal-complete", "goal", g.getString("name"));
            Bukkit.getOnlinePlayers().forEach(o -> plugin.effect(o, true, "title-goal"));
            for (String kind : new String[]{"xp", "sell", "drop"})
                if (g.getDouble(kind + "-boost.multiplier") > 1)
                    Boosts.start(plugin, kind, g.getDouble(kind + "-boost.multiplier"), g.getDouble(kind + "-boost.minutes"));
            commands.addAll(g.getStringList("rewards"));
        }
        if (done || !commands.isEmpty()) plugin.save();
        commands.forEach(c -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
    }

    private void amounts(Player p, String id) {
        if (!open(id)) {
            msg(p, "goal-unknown");
            return;
        }
        if (automatic(id)) {
            msg(p, "goal-automatic");
            return;
        }
        String type = goal(id).getString("type", "MONEY");
        boolean money = type.equalsIgnoreCase("MONEY");
        int[] presets = money ? new int[]{100, 1000, 10000, 100000} : new int[]{1, 16, 64, count(p, icon(type))};
        Menu menu = new Menu(ui("gui-donate-type", "type", type));
        menu.set(4, Menu.icon(icon(type), ui("gui-goal", "goal", goal(id).getString("name")), progress(id)), null);
        for (int i = 0; i < presets.length; i++) {
            int n = presets[i];
            if (n > 0) menu.set(19 + i * 2, Menu.icon(icon(type), ui("gui-donate-button", "amount", n)), c -> confirm(p, id, n));
        }
        menu.set(31, Menu.icon(Material.NAME_TAG, ui("gui-type-amount")), c -> plugin.prompt.number(p, v -> confirm(p, id, v)));
        menu.set(49, Menu.icon(Material.BARRIER, ui("gui-back")), c -> open(p, 0));
        menu.show(p);
    }

    private void confirm(Player p, String id, double requested) {
        ConfigurationSection g = goal(id);
        if (g == null || !open(id)) {
            msg(p, "goal-unknown");
            return;
        }
        if (automatic(id)) {
            msg(p, "goal-automatic");
            return;
        }
        String type = g.getString("type", "MONEY");
        double capped = Math.min(requested, g.getDouble("target") - plugin.data.getDouble("goals." + id));
        double amount = type.equalsIgnoreCase("MONEY") ? capped : Math.floor(capped);
        if (amount <= 0) {
            msg(p, "invalid-amount");
            return;
        }
        Menu.confirm(p, ui("gui-donate-title"), Menu.icon(icon(type), ui("gui-goal", "goal", g.getString("name")), ui("gui-donate-amount", "amount", amount, "type", type)),
                () -> donate(p, id, amount));
    }

    private void donate(Player p, String id, double amount) {
        ConfigurationSection g = goal(id);
        if (g == null || !open(id)) {
            msg(p, "goal-unknown");
            return;
        }
        if (plugin.blocked(p)) return;
        String type = g.getString("type", "MONEY");
        double progress = plugin.data.getDouble("goals." + id);
        double target = g.getDouble("target");
        if (amount > target - progress + 0.001) {
            msg(p, "changed");
            return;
        }
        if (type.equalsIgnoreCase("MONEY")) {
            if (!plugin.charge(p, amount)) return;
        } else {
            Material m = Material.matchMaterial(type);
            if (m == null || count(p, m) < (int) amount) {
                msg(p, "no-items", "item", type);
                return;
            }
            take(p, m, (int) amount);
        }
        if (type.equalsIgnoreCase("MONEY")) plugin.ledger("donations", amount);
        advance(p, id, amount);
        plugin.save();
        msg(p, "donated");
        plugin.effect(p, true, null);
    }
}
