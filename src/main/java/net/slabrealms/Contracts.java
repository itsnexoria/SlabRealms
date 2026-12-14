package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

import static net.slabrealms.SlabRealms.*;

final class Contracts implements CommandExecutor, Listener {
    private final SlabRealms plugin;
    private final Map<UUID, View> views = new HashMap<>();

    private String searchable(String id) {
        String path = "contracts." + id;
        return (plugin.data.getString(path + ".name") + " " + plugin.data.getString(path + ".item", "") + " "
                + plugin.data.getString(path + ".target", "")).toLowerCase();
    }

    Contracts(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) return true;
        if (a.length > 0 && (plugin.jobs.command(p, a) || plugin.market.command(p, a))) return true;
        if (a.length == 0) open(p, 0, false);
        else if (a.length == 1 && a[0].equalsIgnoreCase("create")) builder(p, null, 64, minReward(), 1);
        else if (a.length == 4 && a[0].equalsIgnoreCase("create")) {
            Material m = Material.matchMaterial(a[1]);
            int amount;
            try {
                amount = Integer.parseInt(a[2]);
            } catch (NumberFormatException e) {
                amount = 0;
            }
            confirmCreate(p, m, amount, money(a[3]), 1);
        } else if (a.length == 5 && a[0].equalsIgnoreCase("create")) {
            Material m = Material.matchMaterial(a[1]);
            double amount = money(a[2]), repeats = money(a[4]);
            confirmCreate(p, m, (int) amount, money(a[3]), (int) repeats);
        } else if (a.length == 1 && a[0].equalsIgnoreCase("mine")) open(p, 0, true);
        else if (a.length == 2 && a[0].equalsIgnoreCase("cancel")) confirmCancel(p, a[1]);
        else if (a.length == 1 && a[0].equalsIgnoreCase("collect")) collect(p);
        else msg(p, "contract-usage-all");
        return true;
    }

    double minReward() {
        return plugin.getConfig().getDouble("contracts.minimum-reward");
    }

    boolean owns(Player p, String id) {
        return p.getUniqueId().toString().equals(plugin.data.getString("contracts." + id + ".owner"));
    }

    ItemStack describe(String id, String hint) {
        String path = "contracts." + id;
        if (!type(id).equals("ITEM")) return plugin.jobs.describe(id, hint);
        Material m = Material.valueOf(plugin.data.getString(path + ".item"));
        return Menu.icon(m, ui("gui-contract", "id", id, "item", m.name()),
                ui("gui-by", "player", plugin.data.getString(path + ".name")),
                ui("gui-needs", "count", plugin.data.getInt(path + ".amount")),
                ui("gui-reward-left", "amount", plugin.eco.format(plugin.data.getDouble(path + ".reward"))),
                ui("gui-repeats", "count", plugin.data.getInt(path + ".repeats", 1)),
                ui("gui-expires", "time", timeLeft(plugin.data.getLong(path + ".expires"))), hint);
    }

    String type(String id) {
        return plugin.data.getString("contracts." + id + ".type", "ITEM");
    }

    void open(Player p, int page, boolean mine) {
        Menu menu = new Menu(ui(mine ? "gui-my-contracts" : "gui-contracts"));
        List<String> ids = new ArrayList<>(plugin.keys("contracts"));
        if (mine) ids.removeIf(id -> !owns(p, id) && !plugin.jobs.works(p, id));
        View view = views.computeIfAbsent(p.getUniqueId(), k -> new View());
        String[] filters = {"ALL", "ITEM", "KILL", "BUILD"};
        String filter = filters[view.filter % 4];
        ids.removeIf(id -> (!filter.equals("ALL") && !type(id).equals(filter)) || !searchable(id).contains(view.search));
        if (view.sort % 3 == 1) ids.sort(Comparator.comparingDouble((String id) -> plugin.data.getDouble("contracts." + id + ".reward")).reversed());
        else if (view.sort % 3 == 2) ids.sort(Comparator.comparingLong(id -> plugin.data.getLong("contracts." + id + ".expires")));
        else Collections.reverse(ids);
        menu.set(46, Menu.icon(Material.COMPARATOR, ui("gui-sort", "mode", new String[]{"newest", "reward", "expiring"}[view.sort % 3])), c -> {
            view.sort++;
            open(p, 0, mine);
        });
        menu.set(52, Menu.icon(Material.NAME_TAG, ui("gui-filter", "mode", filter)), c -> {
            view.filter++;
            open(p, 0, mine);
        });
        view.searchButton(plugin, p, menu, () -> open(p, 0, mine));
        menu.pages(p, ids, page, n -> open(p, n, mine), (slot, id) ->
                menu.set(slot, describe(id, !type(id).equals("ITEM") ? ui("gui-options") : ui(mine ? "gui-click-cancel" : "gui-click-deliver")), c -> {
                    if (!type(id).equals("ITEM")) plugin.jobs.menu(p, id);
                    else if (mine) confirmCancel(p, id);
                    else confirmDeliver(p, id);
                }));
        menu.set(48, Menu.icon(Material.WRITABLE_BOOK, ui("gui-create")), c -> builder(p, null, 64, minReward(), 1));
        menu.set(51, Menu.icon(Material.CLOCK, ui("gui-server-button")), c -> plugin.market.open(p));
        menu.set(49, Menu.icon(Material.PAPER, ui(mine ? "gui-all-contracts" : "gui-my-contracts-button")), c -> open(p, 0, !mine));
        menu.set(50, Menu.icon(Material.CHEST, ui("gui-collect")), c -> {
            p.closeInventory();
            collect(p);
        });
        menu.show(p);
    }

    private void builder(Player p, Material m, int amount, double reward, int repeats) {
        int times = Math.max(1, Math.min(plugin.getConfig().getInt("contracts.max-repeats"), repeats));
        int max = plugin.getConfig().getInt("contracts.max-amount");
        int n = Math.max(1, Math.min(max, amount));
        double pay = Math.max(minReward(), reward);
        Menu menu = new Menu(ui("gui-new-contract"));
        menu.onOwnItem = item -> builder(p, item.getType(), n, pay, times);
        menu.set(4, Menu.icon(m == null ? Material.BARRIER : m,
                m == null ? ui("gui-pick-item") : ui("gui-item", "item", m.name())), null);
        int[] amounts = {-64, -16, -1, 0, 0, 0, 1, 16, 64};
        double[] rewards = {-10000, -1000, -100, 0, 0, 0, 100, 1000, 10000};
        for (int i = 0; i < 9; i++) {
            int a = amounts[i];
            double r = rewards[i];
            if (a != 0) menu.set(18 + i, Menu.icon(a < 0 ? Material.RED_DYE : Material.LIME_DYE,
                    ui("gui-amount-step", "value", (a > 0 ? "+" : "") + a)), c -> builder(p, m, n + a, pay, times));
            if (r != 0) menu.set(27 + i, Menu.icon(r < 0 ? Material.RED_DYE : Material.LIME_DYE,
                    ui("gui-reward-step", "value", (r > 0 ? "+" : "") + (long) r)), c -> builder(p, m, n, pay + r, times));
        }
        menu.set(22, Menu.icon(Material.HOPPER, ui("gui-amount-now", "value", n)), null);
        menu.set(31, Menu.icon(Material.GOLD_INGOT, ui("gui-reward-now", "value", plugin.eco.format(pay))), null);
        menu.set(39, Menu.icon(Material.NAME_TAG, ui("gui-type-amount")), c -> plugin.prompt.number(p, v -> builder(p, m, (int) Math.min(v, max), pay, times)));
        menu.set(41, Menu.icon(Material.NAME_TAG, ui("gui-type-reward")), c -> plugin.prompt.number(p, v -> builder(p, m, n, v, times)));
        menu.set(49, Menu.icon(Material.LIME_CONCRETE, ui("gui-continue-button")), c -> {
            if (m != null) confirmCreate(p, m, n, pay, times);
        });
        menu.set(40, Menu.icon(Material.REPEATER, ui("gui-repeats", "count", times), ui("gui-repeats-help"), ui("gui-upfront")),
                c -> builder(p, m, n, pay, times + (c.isRightClick() ? -1 : 1)));
        menu.alternates.put(40, ui("gui-fewer-repeats"));
        if (m != null) {
            double unit = plugin.market.price(m);
            if (unit > 0) menu.set(13, Menu.icon(Material.EMERALD, ui("gui-suggested", "amount", plugin.eco.format(Math.floor(unit * n))), ui("gui-use")),
                    c -> builder(p, m, n, Math.floor(unit * n), times));
        }
        menu.set(45, Menu.icon(Material.ARROW, ui("gui-back")), c -> open(p, 0, false));
        menu.show(p);
    }

    private void confirmCreate(Player p, Material m, int amount, double reward, int repeats) {
        if (m == null || !m.isItem() || m.isAir() || reward <= 0 || repeats < 1) {
            msg(p, "unknown-item");
            return;
        }
        double tax = reward * repeats * plugin.getConfig().getDouble("contracts.tax-percent") / 100;
        Menu.confirm(p, ui("gui-post"), Menu.icon(m, ui("gui-count-item", "count", amount, "item", m.name()),
                ui("gui-reward-left", "amount", plugin.eco.format(reward)), ui("gui-repeats", "count", repeats), ui("gui-total", "amount", plugin.eco.format(reward * repeats + tax))), () -> create(p, m, amount, reward, repeats));
    }

    private void create(Player p, Material m, int amount, double reward, int repeats) {
        var cfg = plugin.getConfig();
        if (amount < 1 || amount > cfg.getInt("contracts.max-amount")) msg(p, "contract-amount", "max", cfg.getInt("contracts.max-amount"));
        else if (repeats > cfg.getInt("contracts.max-repeats")) msg(p, "invalid-amount");
        else {
            String id = post(p, reward, repeats);
            if (id == null) return;
            String path = "contracts." + id;
            plugin.data.set(path + ".item", m.name());
            plugin.data.set(path + ".amount", amount);
            plugin.data.set(path + ".base-amount", amount);
            plugin.data.set(path + ".base-reward", reward);
            plugin.data.set(path + ".repeats", repeats);
            plugin.save();
            broadcast("contract-posted", "player", p.getName(), "count", amount, "item", m.name(), "amount", plugin.eco.format(reward));
        }
    }

    /** Validates, charges escrow plus tax and writes the common fields. Returns null if refused. The caller saves. */
    String post(Player p, double reward, int repeats) {
        if (plugin.blocked(p)) return null;
        var cfg = plugin.getConfig();
        if (reward < minReward()) {
            msg(p, "contract-minimum", "amount", plugin.eco.format(minReward()));
            return null;
        }
        if (plugin.keys("contracts").stream().filter(i -> owns(p, i)).count() >= cfg.getInt("contracts.max-per-player")) {
            msg(p, "contract-limit");
            return null;
        }
        if (!plugin.charge(p, reward * repeats * (1 + cfg.getDouble("contracts.tax-percent") / 100))) return null;
        plugin.ledger("tax", reward * repeats * cfg.getDouble("contracts.tax-percent") / 100);
        int id = plugin.data.getInt("next-contract", 1);
        String path = "contracts." + id;
        plugin.data.set("next-contract", id + 1);
        plugin.data.set(path + ".owner", p.getUniqueId().toString());
        plugin.data.set(path + ".name", p.getName());
        plugin.data.set(path + ".reward", reward);
        plugin.data.set(path + ".expires", expiry(cfg.getDouble("contracts.expiry-hours")));
        return String.valueOf(id);
    }

    private void confirmDeliver(Player p, String id) {
        String path = "contracts." + id;
        if (!plugin.keys("contracts").contains(id)) {
            msg(p, "contract-gone");
            return;
        }
        if (!type(id).equals("ITEM")) return;
        if (owns(p, id)) {
            msg(p, "contract-own");
            return;
        }
        Material m = Material.valueOf(plugin.data.getString(path + ".item"));
        int left = plugin.data.getInt(path + ".amount");
        int n = Math.min(left, count(p, m));
        if (n < 1) {
            msg(p, "no-items", "item", m.name());
            return;
        }
        double pay = share(plugin.data.getDouble(path + ".reward"), n, left);
        Menu.confirm(p, ui("gui-deliver"), Menu.icon(m, ui("gui-part", "count", n, "total", left, "item", m.name()),
                ui("gui-you-get", "amount", plugin.eco.format(pay))), () -> deliver(p, id, n, pay));
    }

    private static double share(double reward, int n, int left) {
        return n == left ? reward : Math.floor(reward * n / left * 100) / 100;
    }

    private void deliver(Player p, String id, int n, double shown) {
        if (plugin.blocked(p)) return;
        String path = "contracts." + id;
        if (!plugin.keys("contracts").contains(id)) {
            msg(p, "contract-gone");
            return;
        }
        String owner = plugin.data.getString(path + ".owner");
        Material m = Material.valueOf(plugin.data.getString(path + ".item"));
        int left = plugin.data.getInt(path + ".amount");
        double reward = plugin.data.getDouble(path + ".reward");
        if (n > left || count(p, m) < n || Math.abs(share(reward, n, left) - shown) > 0.011) {
            msg(p, "changed");
        } else if (shown <= 0) {
            msg(p, "delivery-small");
        } else if (plugin.eco.depositPlayer(p, shown).transactionSuccess()) {
            take(p, m, n);
            String stash = "stash." + owner + "." + m.name();
            plugin.data.set(stash, plugin.data.getInt(stash) + n);
            plugin.market.record(m, shown / n);
            plugin.market.completed(owner, p);
            int repeats = plugin.data.getInt(path + ".repeats", 1);
            if (n == left && repeats > 1) {
                plugin.data.set(path + ".repeats", repeats - 1);
                plugin.data.set(path + ".amount", plugin.data.getInt(path + ".base-amount"));
                plugin.data.set(path + ".reward", plugin.data.getDouble(path + ".base-reward"));
                plugin.data.set(path + ".expires", expiry(plugin.getConfig().getDouble("contracts.expiry-hours")));
            } else if (n == left) plugin.data.set(path, null);
            else {
                plugin.data.set(path + ".amount", left - n);
                plugin.data.set(path + ".reward", reward - shown);
            }
            plugin.save();
            plugin.effect(p, true, null);
            msg(p, "delivered", "count", n, "amount", plugin.eco.format(shown));
            Player o = Bukkit.getPlayer(UUID.fromString(owner));
            if (o != null) msg(o, "items-arrived", "count", n, "id", id);
        }
    }

    void cancel(Player p, String id) {
        confirmCancel(p, id);
    }

    private void confirmCancel(Player p, String id) {
        if (!plugin.keys("contracts").contains(id) || !owns(p, id) || plugin.data.contains("contracts." + id + ".worker")) {
            msg(p, "contract-not-yours");
            return;
        }
        Menu.confirm(p, ui("gui-cancel-title"), describe(id, ui("gui-no-tax-refund")), () -> {
            if (plugin.keys("contracts").contains(id) && !plugin.data.contains("contracts." + id + ".worker") && refund(id)) msg(p, "contract-cancelled");
        });
    }

    private boolean refund(String id) {
        String path = "contracts." + id;
        OfflinePlayer owner = Bukkit.getOfflinePlayer(UUID.fromString(plugin.data.getString(path + ".owner")));
        double escrow = plugin.data.getDouble(path + ".reward")
                + plugin.data.getDouble(path + ".base-reward") * Math.max(0, plugin.data.getInt(path + ".repeats", 1) - 1);
        if (!plugin.eco.depositPlayer(owner, escrow).transactionSuccess()) return false;
        plugin.data.set(path, null);
        plugin.save();
        return true;
    }

    boolean remove(String id) {
        return plugin.keys("contracts").contains(id) && refund(id);
    }

    void expire() {
        for (String id : plugin.keys("contracts")) {
            String path = "contracts." + id;
            if (plugin.data.getLong(path + ".expires") > System.currentTimeMillis()) continue;
            if (plugin.data.getBoolean(path + ".submitted")) {
                plugin.jobs.pay(id); // the owner never reviewed it
                continue;
            }
            Player o = Bukkit.getPlayer(UUID.fromString(plugin.data.getString(path + ".owner")));
            if (refund(id) && o != null) msg(o, "contract-expired", "id", id);
        }
    }

    private void collect(Player p) {
        if (plugin.blocked(p)) return;
        ConfigurationSection s = plugin.data.getConfigurationSection("stash." + p.getUniqueId());
        if (s == null || s.getKeys(false).isEmpty()) {
            msg(p, "collect-none");
            return;
        }
        for (String key : s.getKeys(false)) {
            Material m = Material.valueOf(key);
            int left = s.getInt(key);
            while (left > 0) {
                int n = Math.min(left, m.getMaxStackSize());
                int unfit = p.getInventory().addItem(new ItemStack(m, n)).values().stream().mapToInt(ItemStack::getAmount).sum();
                left -= n - unfit;
                if (unfit > 0) break;
            }
            s.set(key, left > 0 ? left : null);
        }
        plugin.save();
        msg(p, s.getKeys(false).isEmpty() ? "collect-done" : "collect-full");
    }
}
