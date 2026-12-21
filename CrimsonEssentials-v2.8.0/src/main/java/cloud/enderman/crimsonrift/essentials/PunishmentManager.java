package cloud.enderman.crimsonrift.essentials;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PunishmentManager {

    private static final Pattern DURATION_PATTERN = Pattern.compile("(\\d+)(mo|[smhdw])", Pattern.CASE_INSENSITIVE);
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm");

    public record Entry(String name, String reason, String staff, long expiresAtMs) {
        public boolean isPermanent() { return expiresAtMs <= 0L; }
        public boolean isExpired() { return expiresAtMs > 0L && System.currentTimeMillis() > expiresAtMs; }
    }

    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    public PunishmentManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "punishments.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create punishments.yml", e);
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
            plugin.getLogger().log(Level.SEVERE, "Could not save punishments.yml", e);
        }
    }

    public static long parseDurationMs(String input) {
        if (input == null || input.isBlank()) return -1L;
        Matcher m = DURATION_PATTERN.matcher(input.trim());
        long total = 0L;
        boolean matched = false;
        while (m.find()) {
            matched = true;
            long val = Long.parseLong(m.group(1));
            String unit = m.group(2).toLowerCase();
            total += switch (unit) {
                case "s" -> val * 1_000L;
                case "m" -> val * 60_000L;
                case "h" -> val * 3_600_000L;
                case "d" -> val * 86_400_000L;
                case "w" -> val * 604_800_000L;
                case "mo" -> val * 2_592_000_000L;
                default -> 0L;
            };
        }
        return matched && total > 0L ? total : -1L;
    }

    public static String formatRemaining(long expiresAtMs) {
        if (expiresAtMs <= 0L) return "Permanent";
        long sec = Math.max(1L, (expiresAtMs - System.currentTimeMillis()) / 1000L);
        long days = sec / 86400; sec %= 86400;
        long hours = sec / 3600; sec %= 3600;
        long mins = sec / 60; sec %= 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (mins > 0) sb.append(mins).append("m ");
        if (sb.isEmpty() || (days == 0 && hours == 0)) sb.append(sec).append("s");
        return sb.toString().trim();
    }

    private String key(String raw) {
        return raw.toLowerCase().replace(".", "_");
    }

    // --- Bans ---
    public void setBan(String playerName, String reason, String staff, long expiresAtMs) {
        String base = "bans." + playerName.toLowerCase() + ".";
        data.set(base + "name", playerName);
        data.set(base + "reason", reason);
        data.set(base + "staff", staff);
        data.set(base + "expires", expiresAtMs);
        saveAsync();
    }

    public Entry getActiveBan(String playerName) {
        String base = "bans." + playerName.toLowerCase();
        if (!data.contains(base + ".name")) return null;
        Entry e = new Entry(
                data.getString(base + ".name", playerName),
                data.getString(base + ".reason", "No reason given."),
                data.getString(base + ".staff", "Console"),
                data.getLong(base + ".expires", 0L)
        );
        if (e.isExpired()) { data.set(base, null); saveAsync(); return null; }
        return e;
    }

    public boolean unban(String playerName) {
        String base = "bans." + playerName.toLowerCase();
        if (!data.contains(base)) return false;
        data.set(base, null);
        saveAsync();
        return true;
    }

    // --- IP Bans ---
    public void setIpBan(String ip, String reason, String staff) {
        setTempIpBan(ip, reason, staff, 0L);
    }

    public void setTempIpBan(String ip, String reason, String staff, long expiresAtMs) {
        String base = "ipbans." + key(ip) + ".";
        data.set(base + "ip", ip);
        data.set(base + "reason", reason);
        data.set(base + "staff", staff);
        data.set(base + "expires", expiresAtMs);
        saveAsync();
    }

    public Entry getIpBan(String ip) {
        String base = "ipbans." + key(ip);
        if (!data.contains(base + ".ip")) return null;
        Entry e = new Entry(
                data.getString(base + ".ip", ip),
                data.getString(base + ".reason", "IP banned."),
                data.getString(base + ".staff", "Console"),
                data.getLong(base + ".expires", 0L)
        );
        if (e.isExpired()) { data.set(base, null); saveAsync(); return null; }
        return e;
    }

    public boolean unbanIp(String ip) {
        String base = "ipbans." + key(ip);
        if (!data.contains(base)) return false;
        data.set(base, null);
        saveAsync();
        return true;
    }

    // --- Mutes ---
    public void setMute(String playerName, String reason, String staff, long expiresAtMs) {
        String base = "mutes." + playerName.toLowerCase() + ".";
        data.set(base + "name", playerName);
        data.set(base + "reason", reason);
        data.set(base + "staff", staff);
        data.set(base + "expires", expiresAtMs);
        saveAsync();
    }

    public Entry getActiveMute(String playerName) {
        String base = "mutes." + playerName.toLowerCase();
        if (!data.contains(base + ".name")) return null;
        Entry e = new Entry(
                data.getString(base + ".name", playerName),
                data.getString(base + ".reason", "No reason given."),
                data.getString(base + ".staff", "Console"),
                data.getLong(base + ".expires", 0L)
        );
        if (e.isExpired()) { data.set(base, null); saveAsync(); return null; }
        return e;
    }

    public boolean unmute(String playerName) {
        String base = "mutes." + playerName.toLowerCase();
        if (!data.contains(base)) return false;
        data.set(base, null);
        saveAsync();
        return true;
    }

    // --- Jail ---
    public void setJail(String playerName, String reason, String staff, long expiresAtMs) {
        String base = "jails." + playerName.toLowerCase() + ".";
        data.set(base + "name", playerName);
        data.set(base + "reason", reason);
        data.set(base + "staff", staff);
        data.set(base + "expires", expiresAtMs);
        saveAsync();
    }

    public Entry getActiveJail(String playerName) {
        String base = "jails." + playerName.toLowerCase();
        if (!data.contains(base + ".name")) return null;
        Entry e = new Entry(
                data.getString(base + ".name", playerName),
                data.getString(base + ".reason", "Jailed."),
                data.getString(base + ".staff", "Console"),
                data.getLong(base + ".expires", 0L)
        );
        if (e.isExpired()) { data.set(base, null); saveAsync(); return null; }
        return e;
    }

    public boolean unjail(String playerName) {
        String base = "jails." + playerName.toLowerCase();
        if (!data.contains(base)) return false;
        data.set(base, null);
        saveAsync();
        return true;
    }

    // --- Warnings ---
    public int addWarning(String playerName, String reason, String staff) {
        String path = "warnings." + playerName.toLowerCase();
        List<String> list = new ArrayList<>(data.getStringList(path));
        list.add("[" + DATE_FMT.format(new Date()) + "] " + reason + " (by " + staff + ")");
        data.set(path, list);
        saveAsync();
        return list.size();
    }

    public List<String> getWarnings(String playerName) {
        String path = "warnings." + playerName.toLowerCase();
        return data.contains(path) ? data.getStringList(path) : Collections.emptyList();
    }

    public int clearWarnings(String playerName) {
        String path = "warnings." + playerName.toLowerCase();
        int count = data.getStringList(path).size();
        if (count == 0) return 0;
        data.set(path, null);
        saveAsync();
        return count;
    }
}
