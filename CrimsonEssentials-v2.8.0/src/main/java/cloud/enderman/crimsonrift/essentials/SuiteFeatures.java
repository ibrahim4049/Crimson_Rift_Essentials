package cloud.enderman.crimsonrift.essentials;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class SuiteFeatures implements Listener {

    private static final Pattern AD_PATTERN = Pattern.compile(
            "(?i)(https?://\\S+|www\\.\\S+|\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?\\b|\\b[a-z0-9-]+\\.(?:com|net|org|gg|xyz|io|me|tk|ml|cf|ga|info|cloud|aternos)\\b)"
    );
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("MM-dd HH:mm");

    private final CrimsonEssentials plugin;
    private final DataStore store;
    private final EconomyManager economy;
    private final KitManager kits;
    private final ExtraFeatures extras;

    private final Set<UUID> staffChatToggle = ConcurrentHashMap.newKeySet();
    private final Set<UUID> frozenPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastChatMs = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastChatMsg = new ConcurrentHashMap<>();
    private volatile boolean chatMuted = false;

    private record TradeRequest(UUID from, long expiresAtMs) {}
    private final Map<UUID, TradeRequest> tradeRequests = new ConcurrentHashMap<>();

    private static class TradeSession implements InventoryHolder {
        final UUID aId, bId;
        final Inventory inv;
        boolean aReady = false, bReady = false, completed = false;
        TradeSession(UUID aId, UUID bId, Component title) {
            this.aId = aId; this.bId = bId;
            this.inv = Bukkit.createInventory(this, 27, title);
        }
        @Override public Inventory getInventory() { return inv; }
        boolean isA(UUID id) { return aId.equals(id); }
    }

    private static class WarpGuiHolder implements InventoryHolder {
        final Inventory inv;
        WarpGuiHolder(Component title, int size) { this.inv = Bukkit.createInventory(this, size, title); }
        @Override public Inventory getInventory() { return inv; }
    }

    private static class KitGuiHolder implements InventoryHolder {
        final Inventory inv;
        KitGuiHolder(Component title, int size) { this.inv = Bukkit.createInventory(this, size, title); }
        @Override public Inventory getInventory() { return inv; }
    }

    private static class BaltopGuiHolder implements InventoryHolder {
        final Inventory inv;
        BaltopGuiHolder(Component title, int size) { this.inv = Bukkit.createInventory(this, size, title); }
        @Override public Inventory getInventory() { return inv; }
    }

    private static final int[] TRADE_A_SLOTS = {0, 1, 2, 9, 10, 11, 18, 19, 20};
    private static final int[] TRADE_B_SLOTS = {6, 7, 8, 15, 16, 17, 24, 25, 26};
    private static final int TRADE_A_BTN = 21;
    private static final int TRADE_B_BTN = 23;

    public SuiteFeatures(CrimsonEssentials plugin, DataStore store, EconomyManager economy, KitManager kits, ExtraFeatures extras) {
        this.plugin = plugin;
        this.store = store;
        this.economy = economy;
        this.kits = kits;
        this.extras = extras;
    }

    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof TradeSession ts && !ts.completed) {
                cancelTrade(ts);
            }
        }
        staffChatToggle.clear();
        frozenPlayers.clear();
        lastChatMs.clear();
        lastChatMsg.clear();
        tradeRequests.clear();
    }

    private Component msgRaw(String text) {
        String prefix = plugin.getConfig().getString("messages.prefix", "&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &r");
        return ColorUtil.color(prefix + text);
    }

    // --- Chat Moderation & Staff Chat ---

    public boolean isStaffChatToggled(UUID id) { return staffChatToggle.contains(id); }

    public boolean isChatBlocked(Player p, String plainText) {
        if (p.hasPermission("crimsonessentials.admin")) return false;
        if (chatMuted) {
            p.sendMessage(msgRaw("&#FF1E42Chat is currently muted by staff."));
            return true;
        }
        long now = System.currentTimeMillis();
        long slowMs = plugin.getConfig().getLong("chat.slowmode-seconds", 2L) * 1000L;
        if (slowMs > 0) {
            long last = lastChatMs.getOrDefault(p.getUniqueId(), 0L);
            if (now - last < slowMs) {
                p.sendMessage(msgRaw("&#FF6B35Please wait before chatting again."));
                return true;
            }
        }
        if (plugin.getConfig().getBoolean("chat.anti-spam-duplicate", true)) {
            String prev = lastChatMsg.getOrDefault(p.getUniqueId(), "");
            if (!prev.isEmpty() && prev.equalsIgnoreCase(plainText.trim())) {
                p.sendMessage(msgRaw("&#FF6B35Do not repeat the same message."));
                return true;
            }
        }
        if (plugin.getConfig().getBoolean("chat.anti-ad", true) && AD_PATTERN.matcher(plainText).find()) {
            p.sendMessage(msgRaw("&#FF1E42Advertising / links are not allowed."));
            return true;
        }
        if (plugin.getConfig().getBoolean("chat.anti-swear", true)) {
            String lower = plainText.toLowerCase();
            for (String word : plugin.getConfig().getStringList("chat.blocked-words")) {
                if (!word.isBlank() && lower.contains(word.toLowerCase())) {
                    p.sendMessage(msgRaw("&#FF1E42Please keep chat clean."));
                    return true;
                }
            }
        }
        lastChatMs.put(p.getUniqueId(), now);
        lastChatMsg.put(p.getUniqueId(), plainText.trim());
        return false;
    }

    public void sendStaffChat(CommandSender sender, String text) {
        Component formatted = ColorUtil.color("&#FF1E42[&#FFB800ꜱᴛᴀꜰꜰ&#FF1E42] &#FF6B35" + sender.getName() + "&8: &f" + text);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.hasPermission("crimsonessentials.admin")) o.sendMessage(formatted);
        }
        Bukkit.getConsoleSender().sendMessage(formatted);
    }

    public void handleStaffChat(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length == 0 && sender instanceof Player p) {
            boolean on = staffChatToggle.add(p.getUniqueId());
            if (!on) staffChatToggle.remove(p.getUniqueId());
            p.sendMessage(msgRaw("&7Staff chat " + (on ? "&#38D399ON" : "&#FF1E42OFF")));
            return;
        }
        if (args.length == 0) { sender.sendMessage("Usage: /sc <message>"); return; }
        sendStaffChat(sender, String.join(" ", args));
    }

    public void handleClearChat(CommandSender sender) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        Component blank = Component.text(" ");
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.hasPermission("crimsonessentials.admin")) {
                for (int i = 0; i < 80; i++) o.sendMessage(blank);
            }
        }
        Bukkit.getServer().sendMessage(msgRaw("&#FFB800Chat cleared by &#FF6B35" + sender.getName() + "&7."));
    }

    public void handleMuteChat(CommandSender sender) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        chatMuted = !chatMuted;
        Bukkit.getServer().sendMessage(msgRaw("&7Global chat is now " + (chatMuted ? "&#FF1E42MUTED" : "&#38D399UNMUTED") + " &7by &#FFB800" + sender.getName() + "&7."));
    }

    // --- Reports ---

    public void handleReport(Player p, String[] args) {
        if (args.length < 2) { p.sendMessage(msgRaw("&7Usage: &#FFB800/report <player> <reason>")); return; }
        String target = args[0];
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        String entry = "[" + DATE_FMT.format(new Date()) + "] " + p.getName() + " reported " + target + ": " + reason;
        store.addReport(entry);
        p.sendMessage(msgRaw("&#38D399Report submitted against &#FFB800" + target + "&7."));
        Component alert = msgRaw("&#FF1E42[REPORT] &#FFB800" + p.getName() + " &7→ &#FF6B35" + target + "&7: &f" + reason);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.hasPermission("crimsonessentials.admin")) o.sendMessage(alert);
        }
        DiscordLogger.send(plugin, "Player Report", p.getName() + " reported **" + target + "**\nReason: " + reason, 0xFF1E42);
    }

    public void handleReports(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length >= 1 && args[0].equalsIgnoreCase("clear")) {
            store.clearReports();
            sender.sendMessage(msgRaw("&#38D399All reports cleared."));
            return;
        }
        List<String> list = store.getReports();
        if (list.isEmpty()) { sender.sendMessage(msgRaw("&7No reports.")); return; }
        sender.sendMessage(ColorUtil.color("&#FF1E42&l✦ ʀᴇᴘᴏʀᴛꜱ (" + list.size() + ") ✦"));
        int start = Math.max(0, list.size() - 10);
        for (int i = start; i < list.size(); i++) sender.sendMessage(ColorUtil.color("&#FFB800" + (i + 1) + ". &7" + list.get(i)));
    }

    // --- Freeze ---

    public boolean isFrozen(UUID id) { return frozenPlayers.contains(id); }

    public void handleFreeze(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 1) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/freeze <player>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { sender.sendMessage(msgRaw("&#FF1E42Player not found.")); return; }
        boolean on = frozenPlayers.add(t.getUniqueId());
        if (!on) frozenPlayers.remove(t.getUniqueId());
        sender.sendMessage(msgRaw("&#FFB800" + t.getName() + " &7is now " + (on ? "&#FF1E42FROZEN" : "&#38D399UNFROZEN") + "&7."));
        t.sendMessage(msgRaw(on ? "&#FF1E42You have been frozen by staff! Do not log out." : "&#38D399You have been unfrozen."));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFreezeMove(PlayerMoveEvent event) {
        if (!frozenPlayers.contains(event.getPlayer().getUniqueId())) return;
        Location from = event.getFrom(), to = event.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            event.setTo(from);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFreezeTp(PlayerTeleportEvent event) {
        if (frozenPlayers.contains(event.getPlayer().getUniqueId()) && event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFreezeDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && frozenPlayers.contains(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onQuitCleanup(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        staffChatToggle.remove(id);
        tradeRequests.remove(id);
        if (frozenPlayers.remove(id)) {
            Component alert = msgRaw("&#FF1E42[ALERT] Frozen player &#FFB800" + event.getPlayer().getName() + " &7logged out!");
            for (Player o : Bukkit.getOnlinePlayers()) if (o.hasPermission("crimsonessentials.admin")) o.sendMessage(alert);
        }
        if (event.getPlayer().getOpenInventory().getTopInventory().getHolder() instanceof TradeSession ts && !ts.completed) {
            cancelTrade(ts);
        }
    }

    // --- Per-World Disabled Commands ---

    public boolean isCommandDisabledInWorld(Player p, String baseCmd) {
        if (p.hasPermission("crimsonessentials.admin")) return false;
        String clean = baseCmd.startsWith("/") ? baseCmd.substring(1).toLowerCase() : baseCmd.toLowerCase();
        List<String> list = plugin.getConfig().getStringList("disabled-commands-per-world." + p.getWorld().getName());
        for (String s : list) if (s.equalsIgnoreCase(clean)) return true;
        return false;
    }

    // --- Mail ---

    public void handleMail(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("read")) {
            List<String> list = store.getMail(p.getName());
            if (list.isEmpty()) { p.sendMessage(msgRaw("&7No mail.")); return; }
            p.sendMessage(ColorUtil.color("&#FF1E42&l✦ ʏᴏᴜʀ ᴍᴀɪʟ (" + list.size() + ") ✦"));
            for (int i = 0; i < list.size(); i++) p.sendMessage(ColorUtil.color("&#FFB800" + (i + 1) + ". &7" + list.get(i)));
            return;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            store.clearMail(p.getName());
            p.sendMessage(msgRaw("&#38D399Mailbox cleared."));
            return;
        }
        if (args[0].equalsIgnoreCase("send") && args.length >= 3) {
            String target = args[1];
            String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
            store.addMail(target, "[" + DATE_FMT.format(new Date()) + "] " + p.getName() + ": " + text);
            p.sendMessage(msgRaw("&#38D399Mail sent to &#FFB800" + target + "&7."));
            Player online = Bukkit.getPlayerExact(target);
            if (online != null) online.sendMessage(msgRaw("&#38D399You received new mail from &#FFB800" + p.getName() + "&7! Use &#FFB800/mail read&7."));
            return;
        }
        p.sendMessage(msgRaw("&7Usage: &#FFB800/mail <read|clear|send <player> <msg>>"));
    }

    // --- GUI Menus ---

    private ItemStack makeItem(Material mat, String name, String... loreLines) {
        ItemStack is = new ItemStack(mat);
        ItemMeta meta = is.getItemMeta();
        meta.displayName(ColorUtil.color(name));
        if (loreLines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : loreLines) lore.add(ColorUtil.color(line));
            meta.lore(lore);
        }
        is.setItemMeta(meta);
        return is;
    }

    public void openWarpsGui(Player p) {
        Set<String> warps = store.getWarps();
        int size = Math.min(54, Math.max(9, ((warps.size() + 8) / 9) * 9));
        WarpGuiHolder holder = new WarpGuiHolder(ColorUtil.color("&#FF1E42&l✦ ᴡᴀʀᴘꜱ ✦"), size);
        int i = 0;
        for (String w : warps) {
            if (i >= size) break;
            holder.inv.setItem(i++, makeItem(Material.ENDER_PEARL, "&#FFB800" + w, "&7Click to teleport!"));
        }
        p.openInventory(holder.inv);
    }

    public void openKitsGui(Player p) {
        Set<String> list = kits.getKitNames();
        int size = Math.min(54, Math.max(9, ((list.size() + 8) / 9) * 9));
        KitGuiHolder holder = new KitGuiHolder(ColorUtil.color("&#FF1E42&l✦ ᴋɪᴛꜱ ✦"), size);
        int i = 0;
        for (String k : list) {
            if (i >= size) break;
            long rem = kits.getRemainingCooldownSeconds(p.getUniqueId(), k);
            String status = rem > 0 ? "&#FF6B35Cooldown: " + PunishmentManager.formatRemaining(System.currentTimeMillis() + rem * 1000L) : "&#38D399Click to claim!";
            holder.inv.setItem(i++, makeItem(Material.CHEST, "&#FFB800" + k, status));
        }
        p.openInventory(holder.inv);
    }

    public void openBaltopGui(Player p) {
        List<Map.Entry<String, Double>> top = economy.getTopBalances(27);
        BaltopGuiHolder holder = new BaltopGuiHolder(ColorUtil.color("&#FFB800&l✦ ʙᴀʟᴛᴏᴘ ✦"), 27);
        String sym = plugin.getConfig().getString("economy.symbol", "$");
        int i = 0;
        for (var e : top) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.displayName(ColorUtil.color("&#FFB800#" + (i + 1) + " &f" + e.getKey()));
            meta.lore(List.of(ColorUtil.color("&#38D399" + sym + String.format("%.2f", e.getValue()))));
            head.setItemMeta(meta);
            holder.inv.setItem(i++, head);
        }
        p.openInventory(holder.inv);
    }

    // --- Safe Trade ---

    public void handleTrade(Player p, String[] args) {
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/trade <player>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null || t.equals(p)) { p.sendMessage(msgRaw("&#FF1E42Invalid player.")); return; }
        if (!t.getWorld().equals(p.getWorld()) || t.getLocation().distanceSquared(p.getLocation()) > 400) {
            p.sendMessage(msgRaw("&#FF6B35You must be within 20 blocks of &#FFB800" + t.getName() + "&7."));
            return;
        }
        tradeRequests.put(t.getUniqueId(), new TradeRequest(p.getUniqueId(), System.currentTimeMillis() + 30_000L));
        p.sendMessage(msgRaw("&#38D399Trade request sent to &#FFB800" + t.getName() + "&7."));
        t.sendMessage(msgRaw("&#FFB800" + p.getName() + " &7wants to trade! Type &#38D399/tradeaccept&7."));
    }

    public void handleTradeAccept(Player p) {
        TradeRequest req = tradeRequests.remove(p.getUniqueId());
        if (req == null || System.currentTimeMillis() > req.expiresAtMs()) {
            p.sendMessage(msgRaw("&#FF1E42No active trade request."));
            return;
        }
        Player a = Bukkit.getPlayer(req.from());
        if (a == null) { p.sendMessage(msgRaw("&#FF1E42That player went offline.")); return; }
        TradeSession ts = new TradeSession(a.getUniqueId(), p.getUniqueId(), ColorUtil.color("&#FF1E42&l✦ ᴛʀᴀᴅᴇ: " + a.getName() + " ⇄ " + p.getName()));
        ItemStack sep = makeItem(Material.GRAY_STAINED_GLASS_PANE, "&8|");
        for (int slot : new int[]{4, 13, 22, 3, 5, 12, 14}) ts.inv.setItem(slot, sep);
        updateTradeButtons(ts);
        a.openInventory(ts.inv);
        p.openInventory(ts.inv);
    }

    private void updateTradeButtons(TradeSession ts) {
        ts.inv.setItem(TRADE_A_BTN, makeItem(ts.aReady ? Material.LIME_WOOL : Material.RED_WOOL,
                ts.aReady ? "&#38D399LEFT READY" : "&#FF1E42LEFT: Click to Ready"));
        ts.inv.setItem(TRADE_B_BTN, makeItem(ts.bReady ? Material.LIME_WOOL : Material.RED_WOOL,
                ts.bReady ? "&#38D399RIGHT READY" : "&#FF1E42RIGHT: Click to Ready"));
    }

    private boolean containsSlot(int[] arr, int slot) {
        for (int s : arr) if (s == slot) return true;
        return false;
    }

    private void giveOrDrop(Player p, ItemStack item) {
        if (p == null || item == null || item.getType().isAir()) return;
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack rem : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rem);
    }

    private void completeTrade(TradeSession ts) {
        ts.completed = true;
        Player a = Bukkit.getPlayer(ts.aId);
        Player b = Bukkit.getPlayer(ts.bId);
        for (int s : TRADE_A_SLOTS) { ItemStack it = ts.inv.getItem(s); ts.inv.setItem(s, null); giveOrDrop(b != null ? b : a, it); }
        for (int s : TRADE_B_SLOTS) { ItemStack it = ts.inv.getItem(s); ts.inv.setItem(s, null); giveOrDrop(a != null ? a : b, it); }
        if (a != null) { a.closeInventory(); a.sendMessage(msgRaw("&#38D399Trade completed!")); }
        if (b != null) { b.closeInventory(); b.sendMessage(msgRaw("&#38D399Trade completed!")); }
    }

    private void cancelTrade(TradeSession ts) {
        ts.completed = true;
        Player a = Bukkit.getPlayer(ts.aId);
        Player b = Bukkit.getPlayer(ts.bId);
        for (int s : TRADE_A_SLOTS) { ItemStack it = ts.inv.getItem(s); ts.inv.setItem(s, null); giveOrDrop(a, it); }
        for (int s : TRADE_B_SLOTS) { ItemStack it = ts.inv.getItem(s); ts.inv.setItem(s, null); giveOrDrop(b, it); }
        if (a != null && a.getOpenInventory().getTopInventory().equals(ts.inv)) { a.closeInventory(); a.sendMessage(msgRaw("&#FF6B35Trade cancelled.")); }
        if (b != null && b.getOpenInventory().getTopInventory().equals(ts.inv)) { b.closeInventory(); b.sendMessage(msgRaw("&#FF6B35Trade cancelled.")); }
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof WarpGuiHolder) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() != Material.ENDER_PEARL) return;
            String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(clicked.getItemMeta().displayName()).trim();
            Location loc = store.getWarp(name);
            p.closeInventory();
            if (loc != null) extras.teleportWithWarmup(p, loc, msgRaw("&#38D399Teleported to warp &#FFB800" + name + "&7."));
        } else if (holder instanceof KitGuiHolder) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() != Material.CHEST) return;
            String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(clicked.getItemMeta().displayName()).trim();
            p.closeInventory();
            p.performCommand("kit " + name);
        } else if (holder instanceof BaltopGuiHolder) {
            event.setCancelled(true);
        } else if (holder instanceof TradeSession ts) {
            int raw = event.getRawSlot();
            if (raw < 0 || raw >= ts.inv.getSize()) return;
            boolean isA = ts.isA(p.getUniqueId());
            if (raw == TRADE_A_BTN && isA) {
                event.setCancelled(true); ts.aReady = !ts.aReady; updateTradeButtons(ts);
                if (ts.aReady && ts.bReady) completeTrade(ts);
            } else if (raw == TRADE_B_BTN && !isA) {
                event.setCancelled(true); ts.bReady = !ts.bReady; updateTradeButtons(ts);
                if (ts.aReady && ts.bReady) completeTrade(ts);
            } else if ((isA && containsSlot(TRADE_A_SLOTS, raw)) || (!isA && containsSlot(TRADE_B_SLOTS, raw))) {
                ts.aReady = false; ts.bReady = false; updateTradeButtons(ts);
            } else {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onGuiDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof TradeSession || event.getInventory().getHolder() instanceof WarpGuiHolder
                || event.getInventory().getHolder() instanceof KitGuiHolder || event.getInventory().getHolder() instanceof BaltopGuiHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTradeClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof TradeSession ts && !ts.completed) {
            cancelTrade(ts);
        }
    }

    // --- Utility Commands ---

    public void handleCondense(Player p) {
        Material[][] pairs = {
                {Material.IRON_INGOT, Material.IRON_BLOCK},
                {Material.GOLD_INGOT, Material.GOLD_BLOCK},
                {Material.DIAMOND, Material.DIAMOND_BLOCK},
                {Material.EMERALD, Material.EMERALD_BLOCK},
                {Material.COAL, Material.COAL_BLOCK},
                {Material.REDSTONE, Material.REDSTONE_BLOCK},
                {Material.LAPIS_LAZULI, Material.LAPIS_BLOCK},
                {Material.COPPER_INGOT, Material.COPPER_BLOCK}
        };
        int crafted = 0;
        for (Material[] pair : pairs) {
            int count = 0;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && it.getType() == pair[0]) count += it.getAmount();
            }
            int blocks = count / 9;
            if (blocks <= 0) continue;
            p.getInventory().removeItem(new ItemStack(pair[0], blocks * 9));
            giveOrDrop(p, new ItemStack(pair[1], blocks));
            crafted += blocks;
        }
        p.sendMessage(crafted > 0 ? msgRaw("&#38D399Condensed into &#FFB800" + crafted + " &7blocks!") : msgRaw("&7Nothing to condense."));
    }

    public void handleGive(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 2) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/give <player> <material> [amount]")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { sender.sendMessage(msgRaw("&#FF1E42Player not found.")); return; }
        Material mat = Material.matchMaterial(args[1]);
        if (mat == null || !mat.isItem()) { sender.sendMessage(msgRaw("&#FF1E42Invalid item: " + args[1])); return; }
        int amt = 1;
        if (args.length >= 3) { try { amt = Math.max(1, Math.min(640, Integer.parseInt(args[2]))); } catch (NumberFormatException ignored) {} }
        giveOrDrop(t, new ItemStack(mat, amt));
        sender.sendMessage(msgRaw("&#38D399Gave &#FFB800" + amt + "x " + mat.name() + " &7to &#FFB800" + t.getName() + "&7."));
    }

    public void handleSkull(Player p, String[] args) {
        if (!p.hasPermission("crimsonessentials.admin")) { p.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        String name = args.length >= 1 ? args[0] : p.getName();
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(name));
        meta.displayName(ColorUtil.color("&#FFB800" + name + "'s Head"));
        skull.setItemMeta(meta);
        giveOrDrop(p, skull);
        p.sendMessage(msgRaw("&#38D399Received skull of &#FFB800" + name + "&7."));
    }

    public void handleEnchant(Player p, String[] args) {
        if (!p.hasPermission("crimsonessentials.admin")) { p.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/enchant <name> [level]")); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(msgRaw("&#FF1E42Hold an item first.")); return; }
        Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(args[0].toLowerCase()));
        if (ench == null) { p.sendMessage(msgRaw("&#FF1E42Unknown enchantment: " + args[0])); return; }
        int lvl = 1;
        if (args.length >= 2) { try { lvl = Math.max(1, Math.min(255, Integer.parseInt(args[1]))); } catch (NumberFormatException ignored) {} }
        hand.addUnsafeEnchantment(ench, lvl);
        p.sendMessage(msgRaw("&#38D399Applied &#FFB800" + args[0].toLowerCase() + " " + lvl + "&7."));
    }

    public void handleExt(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : (sender instanceof Player p ? p : null);
        if (t == null) return;
        t.setFireTicks(0);
        sender.sendMessage(msgRaw("&#38D399Extinguished &#FFB800" + t.getName() + "&7."));
    }

    public void handleBurn(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 1) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/burn <player> [seconds]")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) return;
        int sec = 5;
        if (args.length >= 2) { try { sec = Math.max(1, Math.min(120, Integer.parseInt(args[1]))); } catch (NumberFormatException ignored) {} }
        t.setFireTicks(sec * 20);
        sender.sendMessage(msgRaw("&#FF6B35Ignited &#FFB800" + t.getName() + " &7for " + sec + "s."));
    }

    public void handlePweather(Player p, String[] args) {
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/pweather <sun|rain|reset>")); return; }
        switch (args[0].toLowerCase()) {
            case "sun", "clear" -> p.setPlayerWeather(WeatherType.CLEAR);
            case "rain", "storm" -> p.setPlayerWeather(WeatherType.DOWNFALL);
            case "reset" -> p.resetPlayerWeather();
            default -> { p.sendMessage(msgRaw("&7Usage: &#FFB800/pweather <sun|rain|reset>")); return; }
        }
        p.sendMessage(msgRaw("&#38D399Personal weather updated."));
    }

    public void handleSudo(CommandSender sender, String[] args) {
        if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 2) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/sudo <player> <command|c:chat>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { sender.sendMessage(msgRaw("&#FF1E42Player not found.")); return; }
        String action = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (action.startsWith("c:")) t.chat(action.substring(2));
        else t.performCommand(action.startsWith("/") ? action.substring(1) : action);
        sender.sendMessage(msgRaw("&#38D399Executed as &#FFB800" + t.getName() + "&7."));
    }

    public void handleEcsee(Player p, String[] args) {
        if (!p.hasPermission("crimsonessentials.admin")) { p.sendMessage(msgRaw("&#FF1E42No permission.")); return; }
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/ecsee <player>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { p.sendMessage(msgRaw("&#FF1E42Player not found.")); return; }
        p.openInventory(t.getEnderChest());
    }

    public void openLinkBook(Player p, String label, String url, String backCommand) {
        String shortUrl = url.length() > 80 ? url.substring(0, 77) + "..." : url;
        Component page = Component.empty()
                .append(ColorUtil.color("&0Opening link:\n\n"))
                .append(ColorUtil.color("&0➤ "))
                .append(ColorUtil.color("&#00AAAA" + shortUrl)
                        .clickEvent(ClickEvent.openUrl(url))
                        .hoverEvent(HoverEvent.showText(ColorUtil.color("&#38D399Click to open " + label))))
                .append(Component.text("\n\n"))
                .append(ColorUtil.color("&#22AA22[Move to website]")
                        .clickEvent(ClickEvent.openUrl(url))
                        .hoverEvent(HoverEvent.showText(ColorUtil.color("&#38D399Open in your browser"))))
                .append(Component.text("\n\n"))
                .append(ColorUtil.color("&#FF3333[Come back]")
                        .clickEvent(ClickEvent.runCommand(backCommand))
                        .hoverEvent(HoverEvent.showText(ColorUtil.color("&7Return"))));
        p.openBook(Book.book(ColorUtil.color("&#FF1E42" + label), Component.text("Crimson Rift"), page));
    }

    public void handleWebsiteLink(Player p, String configKey, String label) {
        String url = plugin.getConfig().getString("links." + configKey, "https://crimson-rift.vercel.app/");
        String backCmd = plugin.getConfig().getString("links.back-command", "/menu");
        openLinkBook(p, label, url, backCmd);
    }
}
