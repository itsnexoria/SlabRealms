package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static net.slabrealms.SlabRealms.*;

final class Bounties implements CommandExecutor, Listener {
    private final SlabRealms plugin;
    private final Map<UUID, Long> tracked = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();

    Bounties(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) return true;
        if (a.length == 0 || a[0].equalsIgnoreCase("list")) open(p, 0);
        else if (a.length == 3 && a[0].equalsIgnoreCase("add")) confirmAdd(p, a[1], money(a[2]));
        else if (a.length == 4 && a[0].equalsIgnoreCase("add") && a[3].equalsIgnoreCase("anon")) add(p, a[1], money(a[2]), true);
        else if (a.length == 2 && a[0].equalsIgnoreCase("add")) pick(p, a[1], plugin.getConfig().getDouble("bounty.minimum"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("track")) track(p, a[1]);
        else if (a.length == 1 && a[0].equalsIgnoreCase("top")) plugin.stats.show(p, "hunters");
        else msg(p, "bounty-usage");
        return true;
    }

    double total(String victim) {
        String path = "bounties." + victim + ".by";
        return plugin.keys(path).stream().mapToDouble(k -> plugin.data.getDouble(path + "." + k + ".amount")).sum();
    }

    private void open(Player p, int page) {
        Menu menu = new Menu(ui("gui-bounties"));
        List<String> ids = new ArrayList<>(plugin.keys("bounties"));
        View view = views.computeIfAbsent(p.getUniqueId(), k -> new View());
        ids.removeIf(id -> !plugin.data.getString("bounties." + id + ".name", "").toLowerCase().contains(view.search));
        if (view.sort % 2 == 0) ids.sort((x, y) -> Double.compare(total(y), total(x)));
        else ids.sort(Comparator.comparing(id -> plugin.data.getString("bounties." + id + ".name", ""), String.CASE_INSENSITIVE_ORDER));
        menu.set(46, Menu.icon(Material.COMPARATOR, ui("gui-sort", "mode", view.sort % 2 == 0 ? "value" : "name")), c -> {
            view.sort++;
            open(p, 0);
        });
        view.searchButton(plugin, p, menu, () -> open(p, 0));
        menu.pages(p, ids, page, n -> open(p, n), (slot, id) -> {
            OfflinePlayer t = Bukkit.getOfflinePlayer(UUID.fromString(id));
            String name = plugin.data.getString("bounties." + id + ".name");
            menu.set(slot, Menu.head(t, ui("gui-target", "player", name), ui("gui-value", "amount", plugin.eco.format(total(id))),
                    ui("gui-left-track"), ui("gui-right-add")), click -> {
                if (click.isRightClick()) pick(p, name, plugin.getConfig().getDouble("bounty.minimum"));
                else {
                    p.closeInventory();
                    track(p, name);
                }
            });
            menu.alternates.put(slot, ui("gui-add-bounty"));
        });
        menu.set(49, Menu.icon(Material.GOLDEN_SWORD, ui("gui-top-hunters")), c -> {
            p.closeInventory();
            plugin.stats.show(p, "hunters");
        });
        menu.show(p);
    }

    private void pick(Player p, String name, double amount) {
        double min = plugin.getConfig().getDouble("bounty.minimum");
        double value = Math.max(min, amount);
        Menu menu = new Menu(ui("gui-bounty-on", "player", name));
        double[] steps = {-10000, -1000, -100, 0, 0, 0, 100, 1000, 10000};
        for (int i = 0; i < steps.length; i++) {
            double step = steps[i];
            if (step != 0) menu.set(18 + i, Menu.icon(step < 0 ? Material.RED_DYE : Material.LIME_DYE,
                    ui("gui-step", "value", (step > 0 ? "+" : "") + (long) step)), c -> pick(p, name, value + step));
        }
        menu.set(22, Menu.icon(Material.GOLD_INGOT, ui("gui-money", "amount", plugin.eco.format(value)), ui("gui-continue")), c -> confirmAdd(p, name, value));
        menu.set(31, Menu.icon(Material.NAME_TAG, ui("gui-type-amount")), c -> plugin.prompt.number(p, v -> pick(p, name, v)));
        menu.set(49, Menu.icon(Material.BARRIER, ui("gui-back")), c -> open(p, 0));
        menu.show(p);
    }

    private void confirmAdd(Player p, String name, double amount) {
        if (amount <= 0) {
            msg(p, "invalid-amount");
            return;
        }
        double fee = plugin.getConfig().getDouble("bounty.anonymous-fee-percent");
        Menu menu = new Menu(ui("gui-place"));
        menu.set(22, Menu.icon(Material.PLAYER_HEAD, ui("gui-target", "player", name), ui("gui-amount", "value", plugin.eco.format(amount)),
                ui("gui-bounty-tax", "percent", plugin.getConfig().getDouble("bounty.tax-percent"))), null);
        menu.set(29, Menu.icon(Material.LIME_CONCRETE, ui("gui-public")), c -> {
            p.closeInventory();
            add(p, name, amount, false);
        });
        menu.set(31, Menu.icon(Material.ENDER_EYE, ui("gui-anonymous"), ui("gui-fee", "amount", plugin.eco.format(amount * fee / 100))), c -> {
            p.closeInventory();
            add(p, name, amount, true);
        });
        menu.set(33, Menu.icon(Material.RED_CONCRETE, ui("gui-cancel")), c -> p.closeInventory());
        menu.show(p);
    }

    private void add(Player p, String name, double amount, boolean anonymous) {
        double fee = anonymous ? amount * plugin.getConfig().getDouble("bounty.anonymous-fee-percent") / 100 : 0;
        Player target = Bukkit.getPlayerExact(name);
        double min = plugin.getConfig().getDouble("bounty.minimum");
        if (target == null || target.equals(p)) {
            msg(p, "bounty-bad-target");
        } else if (amount < min) {
            msg(p, "bounty-minimum", "amount", plugin.eco.format(min));
        } else if (target.getStatistic(Statistic.PLAY_ONE_MINUTE) < plugin.getConfig().getDouble("bounty.protect-playtime-hours") * 72000) {
            msg(p, "bounty-new-player");
        } else if (plugin.data.getLong("protected." + target.getUniqueId()) > System.currentTimeMillis()) {
            msg(p, "bounty-protected");
        } else if (!plugin.blocked(p) && plugin.charge(p, amount + fee)) {
            double value = amount * (1 - plugin.getConfig().getDouble("bounty.tax-percent") / 100);
            String id = target.getUniqueId().toString();
            String path = "bounties." + id + ".by." + p.getUniqueId();
            plugin.ledger("tax", amount - value + fee);
            plugin.data.set("bounties." + id + ".name", target.getName());
            plugin.data.set(path + ".amount", plugin.data.getDouble(path + ".amount") + value);
            plugin.data.set(path + ".expires", expiry(plugin.getConfig().getDouble("bounty.expiry-hours")));
            plugin.save();
            if (anonymous) broadcast("bounty-placed", "player", target.getName(), "amount", plugin.eco.format(total(id)));
            else broadcast("bounty-placed-by", "player", p.getName(), "target", target.getName(), "amount", plugin.eco.format(total(id)));
            plugin.effect(target, false, "title-hunted");
        }
    }

    /** Called once a minute. Only online time in allowed worlds and gamemodes counts. */
    void streaks() {
        var cfg = plugin.getConfig();
        boolean changed = false;
        for (Player p : Bukkit.getOnlinePlayers()) {
            String path = "bounties." + p.getUniqueId();
            if (!plugin.data.contains(path) || p.isDead()
                    || cfg.getStringList("anti-abuse.disabled-worlds").contains(p.getWorld().getName())
                    || cfg.getStringList("anti-abuse.blocked-gamemodes").contains(p.getGameMode().name())) continue;
            int level = plugin.data.getInt(path + ".level");
            if (level >= cfg.getInt("bounty.streak.max-level")) continue;
            int minutes = plugin.data.getInt(path + ".survived") + 1;
            changed = true;
            if (minutes >= Math.max(1, cfg.getInt("bounty.streak.minutes"))) {
                double bonus = Math.floor(total(p.getUniqueId().toString()) * cfg.getDouble("bounty.streak.percent-per-level")) / 100;
                if (bonus > 0 && plugin.eco.depositPlayer(p, bonus).transactionSuccess()) {
                    plugin.data.set(path + ".level", level + 1);
                    plugin.ledger("server-paid", bonus);
                    broadcast("streak", "player", p.getName(), "level", level + 1, "amount", plugin.eco.format(bonus));
                }
                minutes = 0;
            }
            plugin.data.set(path + ".survived", minutes);
        }
        if (changed) plugin.save();
    }

    boolean remove(String name) {
        for (String id : plugin.keys("bounties")) {
            if (!name.equalsIgnoreCase(plugin.data.getString("bounties." + id + ".name"))) continue;
            boolean ok = true;
            for (String by : plugin.keys("bounties." + id + ".by")) {
                String path = "bounties." + id + ".by." + by;
                if (plugin.eco.depositPlayer(Bukkit.getOfflinePlayer(UUID.fromString(by)), plugin.data.getDouble(path + ".amount")).transactionSuccess())
                    plugin.data.set(path, null);
                else ok = false;
            }
            if (ok) plugin.data.set("bounties." + id, null);
            plugin.save();
            return ok;
        }
        return false;
    }

    void expire() {
        boolean changed = false;
        for (String id : plugin.keys("bounties")) {
            for (String by : plugin.keys("bounties." + id + ".by")) {
                String path = "bounties." + id + ".by." + by;
                if (plugin.data.getLong(path + ".expires") > System.currentTimeMillis()) continue;
                OfflinePlayer placer = Bukkit.getOfflinePlayer(UUID.fromString(by));
                double value = plugin.data.getDouble(path + ".amount");
                if (!plugin.eco.depositPlayer(placer, value).transactionSuccess()) continue;
                plugin.data.set(path, null);
                changed = true;
                Player online = Bukkit.getPlayer(placer.getUniqueId());
                if (online != null) msg(online, "bounty-expired", "amount", plugin.eco.format(value));
            }
            if (plugin.keys("bounties." + id + ".by").isEmpty()) {
                plugin.data.set("bounties." + id, null);
                changed = true;
            }
        }
        if (changed) plugin.save();
    }

    private void track(Player p, String name) {
        if (plugin.blocked(p)) return;
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || !p.canSee(t) || !plugin.data.contains("bounties." + t.getUniqueId())) {
            msg(p, "track-none");
            return;
        }
        long now = System.currentTimeMillis();
        long wait = tracked.getOrDefault(p.getUniqueId(), 0L) - now;
        if (wait > 0) {
            msg(p, "track-wait", "seconds", wait / 1000 + 1);
            return;
        }
        if (!t.getWorld().equals(p.getWorld())) {
            msg(p, "track-world", "player", t.getName());
            return;
        }
        tracked.put(p.getUniqueId(), now + plugin.getConfig().getLong("bounty.track-cooldown-seconds") * 1000);
        double dx = t.getLocation().getX() - p.getLocation().getX();
        double dz = t.getLocation().getZ() - p.getLocation().getZ();
        String[] dirs = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        int dir = (int) Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45), 8L);
        long dist = Math.max(100, Math.round(Math.hypot(dx, dz) / 100) * 100);
        msg(p, "track-result", "player", t.getName(), "distance", dist, "direction", dirs[dir]);
        msg(t, "track-warning");
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        String path = "bounties." + victim.getUniqueId();
        if (!plugin.data.contains(path)) return;
        plugin.data.set(path + ".survived", 0); // any death restarts the current streak interval
        if (killer == null || killer.equals(victim) || plugin.blocked(killer)) {
            plugin.save();
            return;
        }
        String pair = "claims." + killer.getUniqueId() + "." + victim.getUniqueId();
        if (plugin.data.getLong(pair) > System.currentTimeMillis()) {
            msg(killer, "claim-cooldown");
            plugin.save();
            return;
        }
        if (sameIp(killer, victim) || sameTeam(killer, victim)) {
            msg(killer, "claim-blocked");
            return;
        }
        double value = total(victim.getUniqueId().toString());
        if (!plugin.eco.depositPlayer(killer, value).transactionSuccess()) return;
        plugin.data.set(path, null);
        plugin.data.set(pair, expiry(plugin.getConfig().getDouble("bounty.repeat-claim-hours")));
        plugin.data.set("protected." + victim.getUniqueId(),
                expiry(plugin.getConfig().getDouble("bounty.protection-after-claim-minutes") / 60));
        plugin.stats.add("hunters", killer, value);
        plugin.save();
        plugin.effect(killer, true, "title-claimed");
        if (plugin.getConfig().getBoolean("bounty.head-drop")) {
            // given to the killer directly so death chests don't capture it
            killer.getInventory().addItem(Menu.head(victim, ui("gui-head", "player", victim.getName()), ui("gui-value", "amount", plugin.eco.format(value))))
                    .values().forEach(i -> killer.getWorld().dropItemNaturally(killer.getLocation(), i));
        }
        broadcast("bounty-claimed", "killer", killer.getName(), "amount", plugin.eco.format(value), "victim", victim.getName());
    }

    // Behind a proxy this needs IP forwarding, otherwise every player shares one address.
    private boolean sameIp(Player a, Player b) {
        return a.getAddress() != null && b.getAddress() != null
                && a.getAddress().getAddress().equals(b.getAddress().getAddress());
    }

    private boolean sameTeam(Player a, Player b) {
        String team = placeholder(a);
        return !team.isEmpty() && team.equals(placeholder(b));
    }

    private String placeholder(Player p) {
        String key = plugin.getConfig().getString("bounty.team-placeholder", "");
        if (key.isEmpty() || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return "";
        try {
            String out = (String) Class.forName("me.clip.placeholderapi.PlaceholderAPI")
                    .getMethod("setPlaceholders", OfflinePlayer.class, String.class)
                    .invoke(null, p, key);
            return out.equals(key) ? "" : out;
        } catch (ReflectiveOperationException ex) {
            return "";
        }
    }
}
