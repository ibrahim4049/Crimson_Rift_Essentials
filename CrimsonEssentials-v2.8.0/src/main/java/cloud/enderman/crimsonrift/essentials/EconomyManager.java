package cloud.enderman.crimsonrift.essentials;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class EconomyManager {

    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    public EconomyManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "economy.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create economy.yml", e);
            }
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public void saveAsync() {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::saveSync);
    }

    public synchronized void saveSync() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save economy.yml", e);
        }
    }

    private String key(String playerName) {
        return playerName.toLowerCase();
    }

    public double getStartingBalance() {
        return plugin.getConfig().getDouble("economy.starting-balance", 100.0);
    }

    public String getCurrencySymbol() {
        return plugin.getConfig().getString("economy.symbol", "$");
    }

    public double getBalance(String playerName) {
        String path = "balances." + key(playerName) + ".amount";
        if (!data.contains(path)) {
            return getStartingBalance();
        }
        return data.getDouble(path, 0.0);
    }

    public void setBalance(String playerName, double amount) {
        String base = "balances." + key(playerName) + ".";
        data.set(base + "name", playerName);
        data.set(base + "amount", Math.max(0.0, amount));
        saveAsync();
    }

    public void deposit(String playerName, double amount) {
        setBalance(playerName, getBalance(playerName) + Math.max(0.0, amount));
    }

    public boolean withdraw(String playerName, double amount) {
        double bal = getBalance(playerName);
        if (amount <= 0 || bal < amount) return false;
        setBalance(playerName, bal - amount);
        return true;
    }

    public List<Map.Entry<String, Double>> getTopBalances(int limit) {
        var sec = data.getConfigurationSection("balances");
        if (sec == null) return Collections.emptyList();
        List<Map.Entry<String, Double>> entries = new ArrayList<>();
        for (String k : sec.getKeys(false)) {
            String name = data.getString("balances." + k + ".name", k);
            double amt = data.getDouble("balances." + k + ".amount", 0.0);
            entries.add(Map.entry(name, amt));
        }
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return entries.size() > limit ? entries.subList(0, limit) : entries;
    }

    public String format(double amount) {
        return getCurrencySymbol() + String.format("%.2f", amount);
    }
}
