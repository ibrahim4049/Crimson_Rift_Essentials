package cloud.enderman.crimsonrift.essentials;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class DataStore {

    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    public DataStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create data.yml", e);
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
            plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", e);
        }
    }

    private void setLoc(String path, Location loc) {
        data.set(path + ".world", loc.getWorld().getName());
        data.set(path + ".x", loc.getX());
        data.set(path + ".y", loc.getY());
        data.set(path + ".z", loc.getZ());
        data.set(path + ".yaw", (double) loc.getYaw());
        data.set(path + ".pitch", (double) loc.getPitch());
        saveAsync();
    }

    private Location getLoc(String path) {
        if (!data.contains(path + ".world")) return null;
        String wName = data.getString(path + ".world");
        if (wName == null) return null;
        World world = Bukkit.getWorld(wName);
        if (world == null) return null;
        return new Location(
                world,
                data.getDouble(path + ".x"),
                data.getDouble(path + ".y"),
                data.getDouble(path + ".z"),
                (float) data.getDouble(path + ".yaw"),
                (float) data.getDouble(path + ".pitch")
        );
    }

    public void setSpawn(Location loc) { setLoc("spawn", loc); }
    public Location getSpawn() { return getLoc("spawn"); }

    public void setJail(Location loc) { setLoc("jail", loc); }
    public Location getJail() { return getLoc("jail"); }

    public void setHome(UUID uuid, String name, Location loc) { setLoc("homes." + uuid + "." + name.toLowerCase(), loc); }
    public Location getHome(UUID uuid, String name) { return getLoc("homes." + uuid + "." + name.toLowerCase()); }

    public boolean deleteHome(UUID uuid, String name) {
        String key = "homes." + uuid + "." + name.toLowerCase();
        if (!data.contains(key)) return false;
        data.set(key, null);
        saveAsync();
        return true;
    }

    public Set<String> getHomes(UUID uuid) {
        var sec = data.getConfigurationSection("homes." + uuid);
        return sec == null ? Collections.emptySet() : sec.getKeys(false);
    }

    public void setWarp(String name, Location loc) { setLoc("warps." + name.toLowerCase(), loc); }
    public Location getWarp(String name) { return getLoc("warps." + name.toLowerCase()); }

    public boolean deleteWarp(String name) {
        String key = "warps." + name.toLowerCase();
        if (!data.contains(key)) return false;
        data.set(key, null);
        saveAsync();
        return true;
    }

    public Set<String> getWarps() {
        var sec = data.getConfigurationSection("warps");
        return sec == null ? Collections.emptySet() : sec.getKeys(false);
    }

    public void setLastSeen(String playerName, long epochMs) {
        data.set("seen." + playerName.toLowerCase(), epochMs);
        saveAsync();
    }

    public long getLastSeen(String playerName) {
        return data.getLong("seen." + playerName.toLowerCase(), 0L);
    }

    // --- Mail ---
    public void addMail(String toPlayerName, String line) {
        String path = "mail." + toPlayerName.toLowerCase();
        List<String> list = new ArrayList<>(data.getStringList(path));
        list.add(line);
        data.set(path, list);
        saveAsync();
    }

    public List<String> getMail(String playerName) {
        String path = "mail." + playerName.toLowerCase();
        return data.contains(path) ? new ArrayList<>(data.getStringList(path)) : Collections.emptyList();
    }

    public void clearMail(String playerName) {
        data.set("mail." + playerName.toLowerCase(), null);
        saveAsync();
    }

    // --- Reports ---
    public void addReport(String entry) {
        List<String> list = new ArrayList<>(data.getStringList("reports"));
        list.add(entry);
        if (list.size() > 100) list.remove(0);
        data.set("reports", list);
        saveAsync();
    }

    public List<String> getReports() {
        return new ArrayList<>(data.getStringList("reports"));
    }

    public void clearReports() {
        data.set("reports", null);
        saveAsync();
    }

    // --- Alt-Account IP Tracking ---
    public List<String> recordIpAndGetAlts(String playerName, String ip) {
        if (ip == null || ip.isBlank()) return Collections.emptyList();
        String ipKey = "ips." + ip.replace(".", "_");
        List<String> names = new ArrayList<>(data.getStringList(ipKey));
        String lower = playerName.toLowerCase();
        boolean exists = names.stream().anyMatch(n -> n.equalsIgnoreCase(lower));
        if (!exists) {
            names.add(playerName);
            data.set(ipKey, names);
            saveAsync();
        }
        List<String> alts = new ArrayList<>();
        for (String n : names) {
            if (!n.equalsIgnoreCase(playerName)) alts.add(n);
        }
        return alts;
    }

    public boolean markFirstJoinIfNew(UUID uuid) {
        String path = "firstjoined." + uuid;
        if (data.getBoolean(path, false)) return false;
        data.set(path, true);
        saveAsync();
        return true;
    }
}
