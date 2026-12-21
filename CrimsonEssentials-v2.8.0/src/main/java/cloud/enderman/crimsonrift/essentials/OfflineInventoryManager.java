package cloud.enderman.crimsonrift.essentials;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.logging.Level;

public class OfflineInventoryManager implements Listener {

    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration data;

    private static class OfflineInvHolder implements InventoryHolder {
        final String targetName;
        final boolean enderChest;
        final Inventory inv;
        OfflineInvHolder(String targetName, boolean enderChest, int size, Component title) {
            this.targetName = targetName.toLowerCase();
            this.enderChest = enderChest;
            this.inv = Bukkit.createInventory(this, size, title);
        }
        @Override public Inventory getInventory() { return inv; }
    }

    public OfflineInventoryManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "offline_invs.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try { file.createNewFile(); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, "Could not create offline_invs.yml", e); }
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public void saveAsync() {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::saveSync);
    }

    public synchronized void saveSync() {
        try { data.save(file); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, "Could not save offline_invs.yml", e); }
    }

    public void saveSnapshot(Player p) {
        String key = p.getName().toLowerCase();
        data.set(key + ".inv", p.getInventory().getContents());
        data.set(key + ".ec", p.getEnderChest().getContents());
        saveAsync();
    }

    public void applyPendingOnJoin(Player p) {
        String key = p.getName().toLowerCase();
        if (data.getBoolean(key + ".inv_dirty", false)) {
            List<?> raw = data.getList(key + ".inv");
            if (raw != null) {
                ItemStack[] items = java.util.Arrays.copyOf(raw.toArray(new ItemStack[0]), p.getInventory().getContents().length);
                p.getInventory().setContents(items);
            }
            data.set(key + ".inv_dirty", false);
            saveAsync();
        }
        if (data.getBoolean(key + ".ec_dirty", false)) {
            List<?> raw = data.getList(key + ".ec");
            if (raw != null) {
                ItemStack[] items = java.util.Arrays.copyOf(raw.toArray(new ItemStack[0]), p.getEnderChest().getContents().length);
                p.getEnderChest().setContents(items);
            }
            data.set(key + ".ec_dirty", false);
            saveAsync();
        }
    }

    public boolean openOffline(Player viewer, String targetName, boolean enderChest) {
        String key = targetName.toLowerCase();
        String path = key + (enderChest ? ".ec" : ".inv");
        if (!data.contains(path)) return false;
        List<?> raw = data.getList(path);
        if (raw == null) return false;

        int size = enderChest ? 27 : 45;
        String label = enderChest ? "ᴏꜰꜰʟɪɴᴇ ᴇᴄ: " : "ᴏꜰꜰʟɪɴᴇ ɪɴᴠ: ";
        OfflineInvHolder holder = new OfflineInvHolder(key, enderChest, size, ColorUtil.color("&#FF1E42&l✦ " + label + targetName));
        ItemStack[] arr = raw.toArray(new ItemStack[0]);
        for (int i = 0; i < Math.min(arr.length, size); i++) {
            holder.inv.setItem(i, arr[i]);
        }
        viewer.openInventory(holder.inv);
        return true;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof OfflineInvHolder holder)) return;
        String path = holder.targetName + (holder.enderChest ? ".ec" : ".inv");
        String dirty = holder.targetName + (holder.enderChest ? ".ec_dirty" : ".inv_dirty");
        ItemStack[] saved = holder.enderChest ? holder.inv.getContents() : java.util.Arrays.copyOf(holder.inv.getContents(), 41);
        data.set(path, saved);
        data.set(dirty, true);
        saveAsync();
    }
}
