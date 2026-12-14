package net.slabrealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Tab implements TabCompleter {
    private final SlabRealms plugin;

    Tab(SlabRealms plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        String sub = a[0].toLowerCase();
        switch (cmd.getName()) {
            case "bounty" -> {
                if (a.length == 1) out.addAll(List.of("add", "list", "track", "top"));
                else if (a.length == 2 && (sub.equals("add") || sub.equals("track")))
                    Bukkit.getOnlinePlayers().stream().filter(o -> !(s instanceof Player p) || p.canSee(o)).forEach(o -> out.add(o.getName()));
                else if (a.length == 4 && sub.equals("add")) out.add("anon");
            }
            case "contract" -> {
                if (a.length == 1) out.addAll(List.of("create", "kill", "build", "daily", "mine", "submit", "abandon", "cancel", "collect", "rate", "rating", "price"));
                else if (a.length == 2 && sub.equals("create"))
                    Arrays.stream(Material.values()).filter(Material::isItem).forEach(m -> out.add(m.name().toLowerCase()));
                else if (a.length == 2 && sub.equals("cancel") && s instanceof Player p)
                    plugin.keys("contracts").stream()
                            .filter(id -> p.getUniqueId().toString().equals(plugin.data.getString("contracts." + id + ".owner")))
                            .forEach(out::add);
            }
            case "goal" -> {
                if (a.length == 1) out.addAll(List.of("donate", "top"));
                else if (a.length == 2 && sub.equals("donate")) out.addAll(plugin.goals.active());
            }
            default -> {
                if (!s.hasPermission("slabrealms.admin")) return out;
                if (a.length == 1) out.addAll(List.of("reload", "bounty", "contract", "goal", "rotate", "economy"));
                else if (a.length == 2 && (sub.equals("bounty") || sub.equals("contract"))) out.addAll(sub.equals("contract") ? List.of("remove", "pay") : List.of("remove"));
                else if (a.length == 2 && sub.equals("goal")) out.add("reset");
                else if (a.length == 3 && sub.equals("bounty")) plugin.keys("bounties").forEach(id -> out.add(plugin.data.getString("bounties." + id + ".name")));
                else if (a.length == 3 && sub.equals("contract")) out.addAll(plugin.keys("contracts"));
                else if (a.length == 3 && sub.equals("goal")) out.addAll(plugin.goals.active());
            }
        }
        String typed = a[a.length - 1].toLowerCase();
        out.removeIf(o -> o == null || !o.toLowerCase().startsWith(typed));
        return out;
    }
}
