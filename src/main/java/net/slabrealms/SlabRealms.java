package net.slabrealms;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.command.CommandExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SlabRealms extends JavaPlugin {
    Economy eco;
    YamlConfiguration data;
    Stats stats;
    Goals goals;
    private static YamlConfiguration messages;
    Prompt prompt;
    Jobs jobs;
    Market market;
    boolean dirty;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        updateConfig();
        loadMessages();
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().severe("No Vault economy found.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        eco = rsp.getProvider();
        File file = new File(getDataFolder(), "data.yml");
        data = new YamlConfiguration();
        if (file.exists()) {
            try {
                data.load(file);
            } catch (Exception e) {
                // never overwrite a data file we could not read
                getLogger().severe("data.yml is unreadable: " + e.getMessage());
                data = null;
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
        }
        stats = new Stats(this);
        prompt = new Prompt(this);
        getServer().getPluginManager().registerEvents(prompt, this);
        Bounties bounties = new Bounties(this);
        market = new Market(this);
        Contracts contracts = new Contracts(this);
        jobs = new Jobs(this, contracts);
        register("bounty", bounties);
        register("contract", contracts);
        goals = new Goals(this);
        register("goal", goals);
        getCommand("slabrealms").setExecutor(new Admin(this, bounties, contracts));
        getServer().getPluginManager().registerEvents(new GoalTracker(this), this);
        getCommand("daily").setExecutor(new Daily(this));
        Tab tab = new Tab(this);
        for (String c : new String[]{"bounty", "contract", "goal", "slabrealms"}) getCommand(c).setTabCompleter(tab);
        Boosts boosts = new Boosts(this);
        getServer().getPluginManager().registerEvents(new DropBoost(this), this);
        if (enabled("AuraSkills")) getServer().getPluginManager().registerEvents(new XpBoost(this), this);
        if (enabled("EconomyShopGUI") || enabled("EconomyShopGUI-Premium"))
            getServer().getPluginManager().registerEvents(new SellBoost(this), this);
        Menu.bedrock = enabled("floodgate") ? new FloodgateForms(this) : null;
        Runnable tick = () -> {
            goals.rotate(false);
            bounties.expire();
            bounties.streaks();
            boosts.checkEnd();
            contracts.expire();
            stats.payTop();
            goals.playtime();
            if (dirty) save();
        };
        Bukkit.getScheduler().runTaskTimer(this, tick, 20L, 1200L);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            Papi papi = new Papi(this);
            Bukkit.getScheduler().runTaskTimer(this, papi::refresh, 1L, 100L);
            papi.register();
        }
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        if (data != null && dirty) save();
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) getLogger().severe("Data save did not finish.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static boolean enabled(String name) {
        return Bukkit.getPluginManager().isPluginEnabled(name);
    }

    List<String> keys(String path) {
        ConfigurationSection s = data.getConfigurationSection(path);
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    static long expiry(double hours) {
        return System.currentTimeMillis() + (long) (hours * 3_600_000);
    }

    static String timeLeft(long until) {
        long m = Math.max(0, until - System.currentTimeMillis()) / 60_000;
        return m / 60 + "h " + m % 60 + "m";
    }

    private <T extends CommandExecutor & Listener> void register(String name, T feature) {
        getCommand(name).setExecutor(feature);
        getServer().getPluginManager().registerEvents(feature, this);
    }

    /** Snapshots on the main thread, writes on a single background thread so saves stay in order. */
    void save() {
        dirty = false;
        String snapshot = data.saveToString();
        writer.execute(() -> {
            try {
                File tmp = new File(getDataFolder(), "data.yml.tmp");
                Files.writeString(tmp.toPath(), snapshot);
                Files.move(tmp.toPath(), new File(getDataFolder(), "data.yml").toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                getLogger().severe("Could not save data: " + e.getMessage());
            }
        });
    }

    private YamlConfiguration bundled(String name) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(getResource(name), StandardCharsets.UTF_8));
    }

    /** Adds missing keys only. An existing goals section is left alone so deleted goals stay deleted. */
    void updateConfig() {
        boolean hasGoals = getConfig().contains("goals", true), changed = false;
        YamlConfiguration def = bundled("config.yml");
        for (String key : def.getKeys(true)) {
            if (def.isConfigurationSection(key) || getConfig().contains(key, true) || (hasGoals && key.startsWith("goals."))) continue;
            getConfig().set(key, def.get(key));
            changed = true;
        }
        if (!changed) return;
        try {
            File file = new File(getDataFolder(), "config.yml");
            Files.copy(file.toPath(), new File(getDataFolder(), "config.yml.bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
            saveConfig();
            getLogger().info("Added new settings to config.yml (old copy: config.yml.bak)");
        } catch (IOException e) {
            getLogger().warning("Could not back up config.yml, not saving: " + e.getMessage());
        }
    }

    void effect(Player p, boolean good, String titleKey) {
        if (!getConfig().getBoolean("effects.enabled")) return;
        p.playSound(p.getLocation(), getConfig().getString("effects." + (good ? "success-sound" : "warning-sound")), 1f, 1f);
        p.getWorld().spawnParticle(good ? Particle.HAPPY_VILLAGER : Particle.ANGRY_VILLAGER, p.getLocation().add(0, 1, 0), 20, 0.5, 0.5, 0.5);
        if (titleKey != null) p.sendTitle(messages.getString(titleKey, "").replace('&', '§'), "", 10, 50, 10);
    }

    void loadMessages() {
        File file = new File(getDataFolder(), "messages.yml");
        if (!file.exists()) saveResource("messages.yml", false);
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        YamlConfiguration def = bundled("messages.yml");
        boolean changed = false;
        for (String key : def.getKeys(false)) {
            if (loaded.contains(key)) continue;
            loaded.set(key, def.get(key));
            changed = true;
        }
        if (changed) {
            try {
                loaded.save(file);
            } catch (IOException e) {
                getLogger().warning("Could not update messages.yml: " + e.getMessage());
            }
        }
        messages = loaded;
    }

    /** pairs: placeholder name, value, ... */
    private static String text(String key, Object... pairs) {
        String out = messages.getString(key, key);
        for (int i = 0; i + 1 < pairs.length; i += 2) out = out.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        return (messages.getString("prefix", "") + out).replace('&', '§');
    }

    static void msg(org.bukkit.command.CommandSender to, String key, Object... pairs) {
        to.sendMessage(text(key, pairs));
    }

    static void broadcast(String key, Object... pairs) {
        Bukkit.broadcastMessage(text(key, pairs));
    }

    /** GUI text from messages.yml, without the chat prefix. Values are inserted after colouring. */
    static String ui(String key, Object... pairs) {
        String out = messages.getString(key, key).replace('&', '§');
        for (int i = 0; i + 1 < pairs.length; i += 2) out = out.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        return out;
    }

    /** Daily totals for the economy dashboard, kept for 30 days. The caller saves. */
    void ledger(String key, double amount) {
        String path = "ledger." + LocalDate.now() + "." + key;
        data.set(path, data.getDouble(path) + amount);
        String oldest = LocalDate.now().minusDays(30).toString();
        for (String day : keys("ledger")) if (day.compareTo(oldest) < 0) data.set("ledger." + day, null);
    }

    boolean allowed(Player p) {
        return !getConfig().getStringList("anti-abuse.disabled-worlds").contains(p.getWorld().getName())
                && !getConfig().getStringList("anti-abuse.blocked-gamemodes").contains(p.getGameMode().name());
    }

    boolean blocked(Player p) {
        if (allowed(p)) return false;
        msg(p, "blocked-here");
        return true;
    }

    /** Returns a positive amount with at most 2 decimals, or -1. */
    static double money(String s) {
        try {
            double d = Math.floor(Double.parseDouble(s) * 100) / 100;
            return Double.isFinite(d) && d > 0 && d <= 1e12 ? d : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    boolean charge(Player p, double amount) {
        if (eco.has(p, amount) && eco.withdrawPlayer(p, amount).transactionSuccess()) return true;
        msg(p, "cannot-afford", "amount", eco.format(amount));
        return false;
    }

    /** Only plain items count, so renamed, enchanted or custom items are never taken. */
    static int count(Player p, Material m) {
        ItemStack plain = new ItemStack(m);
        int n = 0;
        for (ItemStack i : p.getInventory().getStorageContents())
            if (i != null && i.isSimilar(plain)) n += i.getAmount();
        return n;
    }

    static void take(Player p, Material m, int amount) {
        ItemStack plain = new ItemStack(m);
        ItemStack[] items = p.getInventory().getStorageContents();
        for (int s = 0; s < items.length && amount > 0; s++) {
            ItemStack i = items[s];
            if (i == null || !i.isSimilar(plain)) continue;
            int used = Math.min(amount, i.getAmount());
            amount -= used;
            i.setAmount(i.getAmount() - used);
            items[s] = i.getAmount() > 0 ? i : null;
        }
        p.getInventory().setStorageContents(items);
    }
}
