package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.UUID;

import static net.slabrealms.SlabRealms.*;

/** KILL and BUILD contracts: one worker accepts, then kills count or the owner approves the build. */
final class Jobs {
    private final SlabRealms plugin;
    private final Contracts contracts;

    Jobs(SlabRealms plugin, Contracts contracts) {
        this.plugin = plugin;
        this.contracts = contracts;
    }

    boolean command(Player p, String[] a) {
        String sub = a[0].toLowerCase();
        if (sub.equals("kill") && a.length == 4) {
            EntityType mob = Arrays.stream(EntityType.values()).filter(t -> t.name().equalsIgnoreCase(a[1]) && t.isAlive() && t != EntityType.PLAYER).findFirst().orElse(null);
            int count = (int) money(a[2]);
            double reward = money(a[3]);
            if (mob == null || count < 1 || count > 10000 || reward <= 0) msg(p, "invalid-amount");
            else Menu.confirm(p, ui("gui-post-kill"), Menu.icon(Material.IRON_SWORD, ui("gui-kill", "count", count, "mob", mob.name()),
                    ui("gui-reward-left", "amount", plugin.eco.format(reward)), ui("gui-plus-tax")), () -> post(p, "KILL", mob.name(), count, reward));
        } else if (sub.equals("build") && a.length >= 3) {
            String text = String.join(" ", Arrays.copyOfRange(a, 2, a.length)).replaceAll("[§&]", "");
            double reward = money(a[1]);
            if (reward <= 0 || text.length() > 100) msg(p, "invalid-amount");
            else Menu.confirm(p, ui("gui-post-build"), Menu.icon(Material.BRICKS, ui("gui-build"), "§f" + text,
                    ui("gui-reward-left", "amount", plugin.eco.format(reward)), ui("gui-plus-tax")), () -> post(p, "BUILD", text, 1, reward));
        } else if (sub.equals("submit") && a.length == 2) submit(p, a[1]);
        else if (sub.equals("abandon") && a.length == 2) abandon(p, a[1]);
        else return false;
        return true;
    }

    private void post(Player p, String type, String target, int count, double reward) {
        String id = contracts.post(p, reward, 1);
        if (id == null) return;
        String path = "contracts." + id;
        plugin.data.set(path + ".type", type);
        plugin.data.set(path + ".target", target);
        plugin.data.set(path + ".amount", count);
        plugin.save();
        broadcast("job-posted", "player", p.getName(), "type", type.toLowerCase(), "amount", plugin.eco.format(reward));
    }

    private boolean exists(String id) {
        return plugin.keys("contracts").contains(id) && !contracts.type(id).equals("ITEM");
    }

    boolean works(Player p, String id) {
        return p.getUniqueId().toString().equals(plugin.data.getString("contracts." + id + ".worker"));
    }

    ItemStack describe(String id, String hint) {
        String path = "contracts." + id;
        boolean kill = contracts.type(id).equals("KILL");
        String worker = plugin.data.getString(path + ".worker");
        return Menu.icon(kill ? Material.IRON_SWORD : Material.BRICKS, ui(kill ? "gui-kill-title" : "gui-build-title", "id", id),
                kill ? "§f" + plugin.data.getInt(path + ".progress") + "/" + plugin.data.getInt(path + ".amount") + " " + plugin.data.getString(path + ".target")
                        : "§f" + plugin.data.getString(path + ".target"),
                ui("gui-by", "player", plugin.data.getString(path + ".name")),
                ui("gui-reward-left", "amount", plugin.eco.format(plugin.data.getDouble(path + ".reward"))),
                worker == null ? ui("gui-open") : ui("gui-worker", "player", plugin.data.getString(path + ".worker-name"), "rating", plugin.market.rating(worker)),
                plugin.data.getBoolean(path + ".submitted") ? ui("gui-awaiting") : ui("gui-expires", "time", timeLeft(plugin.data.getLong(path + ".expires"))), hint);
    }

    void menu(Player p, String id) {
        if (!exists(id)) {
            msg(p, "contract-gone");
            return;
        }
        String path = "contracts." + id;
        boolean taken = plugin.data.contains(path + ".worker");
        boolean submitted = plugin.data.getBoolean(path + ".submitted");
        Menu menu = new Menu(ui("gui-contract-title", "id", id));
        menu.set(22, describe(id, ""), null);
        if (contracts.owns(p, id)) {
            if (submitted) {
                menu.set(29, Menu.icon(Material.LIME_CONCRETE, ui("gui-approve")), c -> {
                    p.closeInventory();
                    if (exists(id) && plugin.data.getBoolean(path + ".submitted")) pay(id);
                });
                menu.set(33, Menu.icon(Material.RED_CONCRETE, ui("gui-reject")), c -> {
                    p.closeInventory();
                    reject(p, id);
                });
            } else if (!taken) menu.set(31, Menu.icon(Material.BARRIER, ui("gui-cancel-contract")), c -> {
                p.closeInventory();
                contracts.cancel(p, id);
            });
        } else if (!taken) menu.set(31, Menu.icon(Material.LIME_CONCRETE, ui("gui-accept")), c -> {
            p.closeInventory();
            accept(p, id);
        });
        else if (works(p, id) && !submitted) {
            if (contracts.type(id).equals("BUILD")) menu.set(29, Menu.icon(Material.LIME_CONCRETE, ui("gui-submit")), c -> {
                p.closeInventory();
                submit(p, id);
            });
            menu.set(33, Menu.icon(Material.RED_CONCRETE, ui("gui-abandon")), c -> {
                p.closeInventory();
                abandon(p, id);
            });
        }
        menu.set(49, Menu.icon(Material.ARROW, ui("gui-back")), c -> contracts.open(p, 0, false));
        menu.show(p);
    }

    private void renew(String path) {
        plugin.data.set(path + ".expires", expiry(plugin.getConfig().getDouble("contracts.expiry-hours")));
    }

    private void accept(Player p, String id) {
        String path = "contracts." + id;
        if (plugin.blocked(p)) return;
        if (!exists(id) || contracts.owns(p, id) || plugin.data.contains(path + ".worker")) msg(p, "job-unavailable");
        else if (plugin.keys("contracts").stream().filter(i -> works(p, i)).count() >= plugin.getConfig().getInt("contracts.max-accepted")) msg(p, "job-limit");
        else {
            plugin.data.set(path + ".worker", p.getUniqueId().toString());
            plugin.data.set(path + ".worker-name", p.getName());
            renew(path);
            plugin.save();
            msg(p, "job-accepted", "id", id);
            notify(plugin.data.getString(path + ".owner"), "job-taken-owner", "player", p.getName(), "id", id,
                    "rating", plugin.market.rating(p.getUniqueId().toString()));
        }
    }

    private void abandon(Player p, String id) {
        String path = "contracts." + id;
        if (!exists(id) || !works(p, id) || plugin.data.getBoolean(path + ".submitted")) {
            msg(p, "job-unavailable");
            return;
        }
        for (String key : new String[]{".worker", ".worker-name", ".progress"}) plugin.data.set(path + key, null);
        plugin.save();
        msg(p, "job-abandoned", "id", id);
    }

    private void submit(Player p, String id) {
        String path = "contracts." + id;
        if (!exists(id) || !works(p, id) || !contracts.type(id).equals("BUILD") || plugin.data.getBoolean(path + ".submitted")) {
            msg(p, "job-unavailable");
            return;
        }
        plugin.data.set(path + ".submitted", true);
        renew(path);
        plugin.save();
        msg(p, "job-submitted");
        notify(plugin.data.getString(path + ".owner"), "job-review", "player", p.getName(), "id", id);
    }

    private void reject(Player p, String id) {
        String path = "contracts." + id;
        if (!exists(id) || !contracts.owns(p, id) || !plugin.data.getBoolean(path + ".submitted")) return;
        plugin.data.set(path + ".submitted", null);
        renew(path);
        plugin.save();
        notify(plugin.data.getString(path + ".worker"), "job-rejected", "id", id);
    }

    boolean pay(String id) {
        String path = "contracts." + id;
        if (!exists(id) || !plugin.data.contains(path + ".worker")) return false;
        String worker = plugin.data.getString(path + ".worker");
        String owner = plugin.data.getString(path + ".owner");
        double reward = plugin.data.getDouble(path + ".reward");
        OfflinePlayer w = Bukkit.getOfflinePlayer(UUID.fromString(worker));
        if (!plugin.eco.depositPlayer(w, reward).transactionSuccess()) return false;
        String name = plugin.data.getString(path + ".worker-name");
        plugin.data.set(path, null);
        plugin.market.completed(owner, w.getUniqueId(), name);
        plugin.save();
        notify(worker, "job-paid", "id", id, "amount", plugin.eco.format(reward));
        notify(owner, "job-done-owner", "id", id, "player", name);
        notify(owner, "rate-hint", "player", name);
        return true;
    }

    void kill(Player p, String mob) {
        if (!plugin.allowed(p)) return;
        for (String id : plugin.keys("contracts")) {
            String path = "contracts." + id;
            if (!works(p, id) || !contracts.type(id).equals("KILL") || !mob.equals(plugin.data.getString(path + ".target"))) continue;
            int target = plugin.data.getInt(path + ".amount");
            int count = Math.min(target, plugin.data.getInt(path + ".progress") + 1);
            plugin.data.set(path + ".progress", count);
            plugin.dirty = true;
            if (count >= target) pay(id);
            else if (count % 10 == 0) msg(p, "job-progress", "id", id, "count", count, "target", target);
            return; // one kill counts for one contract
        }
    }

    private static void notify(String uuid, String key, Object... pairs) {
        Player p = Bukkit.getPlayer(UUID.fromString(uuid));
        if (p != null) msg(p, key, pairs);
    }
}
