package cloud.enderman.crimsonrift.essentials;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class KitManager {

    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    public KitManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create kits.yml", e);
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
            plugin.getLogger().log(Level.SEVERE, "Could not save kits.yml", e);
        }
    }

    public Set<String> getKitNames() {
        var sec = data.getConfigurationSection("kits");
        return sec == null ? Collections.emptySet() : sec.getKeys(false);
    }

    public boolean exists(String name) {
        return data.contains("kits." + name.toLowerCase());
    }

    public void createKit(String name, int cooldownSeconds, Player creator) {
        String base = "kits." + name.toLowerCase() + ".";
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : creator.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
            }
        }
        data.set(base + "cooldown", Math.max(0, cooldownSeconds));
        data.set(base + "items", items);
        saveAsync();
    }

    public boolean deleteKit(String name) {
        String base = "kits." + name.toLowerCase();
        if (!data.contains(base)) return false;
        data.set(base, null);
        saveAsync();
        return true;
    }

    public long getRemainingCooldownSeconds(UUID uuid, String kitName) {
        String k = kitName.toLowerCase();
        long cdSec = data.getLong("kits." + k + ".cooldown", 0L);
        if (cdSec <= 0L) return 0L;
        long lastClaim = data.getLong("cooldowns." + uuid + "." + k, 0L);
        if (lastClaim <= 0L) return 0L;
        long expireMs = lastClaim + (cdSec * 1_000L);
        long rem = expireMs - System.currentTimeMillis();
        return rem > 0 ? (long) Math.ceil(rem / 1000.0) : 0L;
    }

    @SuppressWarnings("unchecked")
    public void giveKit(Player player, String kitName) {
        String k = kitName.toLowerCase();
        List<?> rawList = data.getList("kits." + k + ".items");
        if (rawList != null) {
            for (Object obj : rawList) {
                if (obj instanceof ItemStack stack) {
                    var leftover = player.getInventory().addItem(stack.clone());
                    for (ItemStack drop : leftover.values()) {
                        player.getWorld().dropItemNaturally(player.getLocation(), drop);
                    }
                }
            }
        }
        data.set("cooldowns." + player.getUniqueId() + "." + k, System.currentTimeMillis());
        saveAsync();
    }
}
