package net.slabrealms;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static net.slabrealms.SlabRealms.*;

/** Ratings, price history and server daily contracts. */
final class Market {
    private final SlabRealms plugin;

    Market(SlabRealms plugin) {
        this.plugin = plugin;
    }

    boolean command(Player p, String[] a) {
        String sub = a[0].toLowerCase();
        if (sub.equals("daily") && a.length == 1) open(p);
        else if (sub.equals("rate") && a.length == 3) rate(p, a[1], (int) money(a[2]));
        else if (sub.equals("rating") && a.length == 2) {
            String id = find(a[1]);
            msg(p, "rating", "player", a[1], "rating", id == null ? "no ratings" : rating(id));
        } else if (sub.equals("price") && a.length == 2) {
            Material m = Material.matchMaterial(a[1]);
            if (m == null) msg(p, "unknown-item");
            else if (price(m) <= 0) msg(p, "price-none", "item", m.name());
            else msg(p, "price", "item", m.name(), "amount", plugin.eco.format(price(m)));
        } else return false;
        return true;
    }

    private String find(String name) {
        return plugin.keys("names").stream().filter(id -> name.equalsIgnoreCase(plugin.stats.name(id))).findFirst().orElse(null);
    }

    void completed(String owner, Player worker) {
        completed(owner, worker.getUniqueId(), worker.getName());
        Player o = org.bukkit.Bukkit.getPlayer(UUID.fromString(owner));
        if (o != null) msg(o, "rate-hint", "player", worker.getName());
    }

    /** Lets the owner rate the worker once. The caller saves. */
    void completed(String owner, UUID worker, String name) {
        plugin.data.set("names." + worker, name);
        plugin.data.set("rateable." + owner + "." + worker, true);
    }

    private void rate(Player p, String name, int stars) {
        String worker = find(name);
        String pending = "rateable." + p.getUniqueId() + "." + worker;
        if (worker == null || stars < 1 || stars > 5 || !plugin.data.getBoolean(pending)) {
            msg(p, "rate-none");
            return;
        }
        // one score per owner, so repeat trades between friends can't stack ratings
        plugin.data.set("ratings." + worker + "." + p.getUniqueId(), stars);
        plugin.data.set(pending, null);
        plugin.save();
        msg(p, "rate-done");
    }

    String rating(String worker) {
        List<String> by = plugin.keys("ratings." + worker);
        if (by.isEmpty()) return "unrated";
        double average = by.stream().mapToInt(k -> plugin.data.getInt("ratings." + worker + "." + k)).average().orElse(0);
        return Math.round(average * 10) / 10.0 + "/5 (" + by.size() + ")";
    }

    void record(Material m, double unit) {
        List<Double> list = new ArrayList<>(plugin.data.getDoubleList("prices." + m.name()));
        list.add(unit);
        if (list.size() > 20) list.remove(0);
        plugin.data.set("prices." + m.name(), list);
    }

    /** Median of recent sales, or 0 if there are none. */
    double price(Material m) {
        List<Double> list = new ArrayList<>(plugin.data.getDoubleList("prices." + m.name()));
        if (list.isEmpty()) return 0;
        Collections.sort(list);
        return list.get(list.size() / 2);
    }

    /** The same offers all day, picked from the pool using the date as the seed. */
    private List<String> offers() {
        List<String> pool = new ArrayList<>(plugin.getConfig().getStringList("server-contracts.pool"));
        Collections.shuffle(pool, new Random(LocalDate.now().toEpochDay()));
        return pool.subList(0, Math.min(pool.size(), Math.min(45, plugin.getConfig().getInt("server-contracts.per-day"))));
    }

    void open(Player p) {
        Menu menu = new Menu(ui("gui-server-title"));
        int slot = 0;
        for (String offer : offers()) {
            String[] part = offer.split(":");
            Material m = part.length == 3 ? Material.matchMaterial(part[0]) : null;
            int amount = part.length == 3 ? (int) money(part[1]) : 0;
            double reward = part.length == 3 ? money(part[2]) : 0;
            if (m == null || amount < 1 || reward <= 0) {
                plugin.getLogger().warning("Bad server contract: " + offer);
                continue;
            }
            menu.set(slot++, Menu.icon(m, ui("gui-count-item", "count", amount, "item", m.name()), ui("gui-reward-left", "amount", plugin.eco.format(reward)), ui("gui-click-deliver")),
                    c -> Menu.confirm(p, ui("gui-server-confirm"), Menu.icon(m, ui("gui-count-item", "count", amount, "item", m.name()),
                            ui("gui-you-get", "amount", plugin.eco.format(reward))), () -> deliver(p, offer, m, amount, reward)));
        }
        menu.show(p);
    }

    private void deliver(Player p, String offer, Material m, int amount, double reward) {
        if (plugin.blocked(p) || !offers().contains(offer)) return;
        var cfg = plugin.getConfig();
        String day = "server." + LocalDate.now() + "." + offer.replace('.', '_');
        List<String> done = new ArrayList<>(plugin.data.getStringList(day));
        String ip = p.getAddress() == null ? "" : p.getAddress().getAddress().getHostAddress();
        String entry = p.getUniqueId() + "|" + ip;
        boolean used = done.stream().anyMatch(d -> d.startsWith(p.getUniqueId() + "|")
                || (cfg.getBoolean("server-contracts.one-per-ip") && d.endsWith("|" + ip)));
        if (used || done.size() >= cfg.getInt("server-contracts.completions-per-day")) msg(p, "server-unavailable");
        else if (count(p, m) < amount) msg(p, "no-items", "item", m.name());
        else if (plugin.eco.depositPlayer(p, reward).transactionSuccess()) {
            take(p, m, amount);
            done.add(entry);
            plugin.ledger("server-paid", reward);
            for (String old : plugin.keys("server"))
                if (!old.equals(LocalDate.now().toString())) plugin.data.set("server." + old, null);
            plugin.data.set(day, done);
            plugin.save();
            msg(p, "server-done", "amount", plugin.eco.format(reward));
            plugin.effect(p, true, null);
        }
    }
}
