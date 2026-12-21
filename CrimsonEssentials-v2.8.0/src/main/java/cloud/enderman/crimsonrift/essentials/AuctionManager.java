package cloud.enderman.crimsonrift.essentials;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class AuctionManager implements Listener {

    private final CrimsonEssentials plugin;
    private final EconomyManager economy;
    private final File file;
    private FileConfiguration data;

    private static class AhHolder implements InventoryHolder {
        final Inventory inv;
        final List<String> listingIds = new ArrayList<>();
        AhHolder(Component title) { this.inv = Bukkit.createInventory(this, 54, title); }
        @Override public Inventory getInventory() { return inv; }
    }

    public AuctionManager(CrimsonEssentials plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
        this.file = new File(plugin.getDataFolder(), "auctions.yml");
        reload();
    }

    public void reload() {
        if (!file.exists()) {
            plugin.getDataFolder().mkdirs();
            try { file.createNewFile(); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, "Could not create auctions.yml", e); }
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public void saveAsync() {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, this::saveSync);
    }

    public synchronized void saveSync() {
        try { data.save(file); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, "Could not save auctions.yml", e); }
    }

    private Component msgRaw(String text) {
        String prefix = plugin.getConfig().getString("messages.prefix", "&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &r");
        return ColorUtil.color(prefix + text);
    }

    public void handleCommand(Player p, String[] args) {
        if (args.length == 0) {
            openGui(p);
            return;
        }
        if (args[0].equalsIgnoreCase("sell")) {
            if (args.length < 2) { p.sendMessage(msgRaw("&7Usage: &#FFB800/ah sell <price>")); return; }
            double price;
            try { price = Double.parseDouble(args[1]); } catch (NumberFormatException e) { p.sendMessage(msgRaw("&#FF1E42Invalid price.")); return; }
            if (price <= 0 || price > 10_000_000) { p.sendMessage(msgRaw("&#FF1E42Price must be between 1 and 10,000,000.")); return; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) { p.sendMessage(msgRaw("&#FF1E42Hold an item to list.")); return; }

            int max = plugin.getConfig().getInt("auction.max-listings-per-player", 5);
            if (countListings(p.getName()) >= max && !p.hasPermission("crimsonessentials.admin")) {
                p.sendMessage(msgRaw("&#FF1E42You reached your max of &#FFB800" + max + " &7active listings."));
                return;
            }
            String id = String.valueOf(System.currentTimeMillis());
            String base = "listings." + id + ".";
            data.set(base + "seller", p.getName());
            data.set(base + "price", price);
            data.set(base + "item", hand.clone());
            saveAsync();
            p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            p.sendMessage(msgRaw("&#38D399Listed item on &#FFB800/ah &7for &#38D399" + economy.format(price) + "&7!"));
            return;
        }
        p.sendMessage(msgRaw("&7Usage: &#FFB800/ah &8| &#FFB800/ah sell <price>"));
    }

    private int countListings(String seller) {
        ConfigurationSection sec = data.getConfigurationSection("listings");
        if (sec == null) return 0;
        int c = 0;
        for (String id : sec.getKeys(false)) {
            if (seller.equalsIgnoreCase(sec.getString(id + ".seller", ""))) c++;
        }
        return c;
    }

    public void openGui(Player p) {
        AhHolder holder = new AhHolder(ColorUtil.color("&#FF1E42&l✦ ᴀᴜᴄᴛɪᴏɴ ʜᴏᴜꜱᴇ ✦"));
        ConfigurationSection sec = data.getConfigurationSection("listings");
        if (sec != null) {
            int slot = 0;
            for (String id : sec.getKeys(false)) {
                if (slot >= 54) break;
                ItemStack raw = sec.getItemStack(id + ".item");
                if (raw == null || raw.getType().isAir()) continue;
                String seller = sec.getString(id + ".seller", "Unknown");
                double price = sec.getDouble(id + ".price", 0.0);

                ItemStack display = raw.clone();
                ItemMeta meta = display.getItemMeta();
                List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
                lore.add(Component.empty());
                lore.add(ColorUtil.color("&7Seller: &#FFB800" + seller));
                lore.add(ColorUtil.color("&7Price: &#38D399" + economy.format(price)));
                lore.add(ColorUtil.color(seller.equalsIgnoreCase(p.getName()) ? "&#FF6B35Click to cancel listing" : "&#38D399Click to buy!"));
                meta.lore(lore);
                display.setItemMeta(meta);

                holder.inv.setItem(slot, display);
                holder.listingIds.add(id);
                slot++;
            }
        }
        p.openInventory(holder.inv);
    }

    private void giveOrDrop(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack rem : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rem);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (!(event.getInventory().getHolder() instanceof AhHolder holder)) return;
        event.setCancelled(true);

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= holder.listingIds.size()) return;
        String id = holder.listingIds.get(slot);
        String base = "listings." + id;
        if (!data.contains(base + ".item")) { p.sendMessage(msgRaw("&#FF6B35That listing is no longer available.")); openGui(p); return; }

        String seller = data.getString(base + ".seller", "");
        double price = data.getDouble(base + ".price", 0.0);
        ItemStack item = data.getItemStack(base + ".item");
        if (item == null) { data.set(base, null); saveAsync(); openGui(p); return; }

        if (seller.equalsIgnoreCase(p.getName())) {
            data.set(base, null);
            saveAsync();
            giveOrDrop(p, item);
            p.sendMessage(msgRaw("&#FF6B35Listing cancelled and item returned."));
            openGui(p);
            return;
        }
        if (!economy.withdraw(p.getName(), price)) {
            p.sendMessage(msgRaw("&#FF1E42Not enough balance! Need &#FFB800" + economy.format(price) + "&7."));
            return;
        }
        economy.deposit(seller, price);
        data.set(base, null);
        saveAsync();
        giveOrDrop(p, item);
        p.sendMessage(msgRaw("&#38D399Purchased item from &#FFB800" + seller + " &7for &#38D399" + economy.format(price) + "&7!"));
        Player onlineSeller = Bukkit.getPlayerExact(seller);
        if (onlineSeller != null) onlineSeller.sendMessage(msgRaw("&#38D399" + p.getName() + " &7bought your &#FFB800/ah &7item for &#38D399" + economy.format(price) + "&7!"));
        openGui(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AhHolder) event.setCancelled(true);
    }
}
