package cloud.enderman.crimsonrift.essentials;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class CrimsonEssentials extends JavaPlugin implements Listener, TabCompleter {

    private record TpaRequest(UUID requester, long expiresAtMs) {}

    private DataStore store;
    private PunishmentManager punishments;
    private EconomyManager economy;
    private KitManager kits;
    private ExtraFeatures extras;
    private SuiteFeatures suite;
    private AuctionManager auctions;
    private DatabaseManager db;
    private ProxyBridge proxy;
    private OfflineInventoryManager offlineInvs;

    private final Map<UUID, TpaRequest> tpaRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Location> backLocations = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> lastMessenger = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> ignoredPlayers = new ConcurrentHashMap<>();

    private final Set<UUID> godPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> vanishedPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> afkPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> socialSpy = ConcurrentHashMap.newKeySet();

    private static final String[] ALL_COMMANDS = {
            "tpa", "tpaccept", "tpdeny", "tphere", "tp", "tpall", "rtp", "top", "jump", "near",
            "lobby", "spawn", "setspawn", "sethome", "home", "delhome", "homes",
            "warp", "setwarp", "delwarp", "warps", "warpsgui", "back",
            "bal", "pay", "eco", "baltop", "baltopgui", "sell", "ah", "trade", "tradeaccept",
            "kit", "kits", "kitsgui", "createkit", "delkit",
            "fly", "heal", "feed", "gm", "speed", "enderchest", "ecsee", "workbench", "anvil", "loom", "smithing", "trash", "condense",
            "fix", "give", "skull", "enchant", "itemname", "lore", "ext", "burn", "sudo",
            "msg", "r", "mail", "ignore", "socialspy", "sc", "clearchat", "mutechat", "report", "reports",
            "god", "vanish", "freeze", "invsee", "clear",
            "kick", "ban", "tempban", "unban", "banip", "tempbanip", "unbanip", "mute", "tempmute", "unmute",
            "setjail", "jail", "unjail", "warn", "warnings", "clearwarnings", "whois",
            "broadcast", "hat", "afk", "nick", "suicide", "ping", "playtime", "seen", "ptime", "pweather", "server", "website", "discord", "vote", "ereload"
    };

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.store = new DataStore(this);
        this.punishments = new PunishmentManager(this);
        this.economy = new EconomyManager(this);
        this.kits = new KitManager(this);
        this.extras = new ExtraFeatures(this);
        this.suite = new SuiteFeatures(this, store, economy, kits, extras);
        this.auctions = new AuctionManager(this, economy);
        this.db = new DatabaseManager(this);
        this.proxy = new ProxyBridge(this);
        this.offlineInvs = new OfflineInventoryManager(this);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(extras, this);
        getServer().getPluginManager().registerEvents(suite, this);
        getServer().getPluginManager().registerEvents(auctions, this);
        getServer().getPluginManager().registerEvents(offlineInvs, this);

        if (getServer().getPluginManager().isPluginEnabled("Vault")) {
            VaultEconomyHook.register(this, economy);
        }
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new PapiExpansion(this, economy, store, punishments, extras).register();
            getLogger().info("Registered PlaceholderAPI expansion (%crimsonessentials_*%)!");
        }

        for (String name : ALL_COMMANDS) {
            var cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }
        getLogger().info("CrimsonEssentials v2.8.0 enabled (" + ALL_COMMANDS.length + " commands | Paper 1.21.11)");
    }

    @Override
    public void onDisable() {
        if (suite != null) suite.shutdown();
        if (extras != null) extras.shutdown();
        if (store != null) store.saveSync();
        if (punishments != null) punishments.saveSync();
        if (economy != null) economy.saveSync();
        if (kits != null) kits.saveSync();
        if (auctions != null) auctions.saveSync();
        if (offlineInvs != null) offlineInvs.saveSync();
        if (proxy != null) proxy.shutdown();
        if (db != null) db.close();
        tpaRequests.clear(); backLocations.clear(); lastMessenger.clear();
        godPlayers.clear(); vanishedPlayers.clear(); afkPlayers.clear(); socialSpy.clear();
    }

    public boolean isAfk(UUID uuid) { return afkPlayers.contains(uuid); }

    public void setAfk(Player p, boolean on) {
        if (on) afkPlayers.add(p.getUniqueId());
        else afkPlayers.remove(p.getUniqueId());
        Bukkit.getServer().sendMessage(ColorUtil.color("&#A0A0B0* &#FFB800" + p.getName() + (on ? " &7is now AFK." : " &7is no longer AFK.")));
    }

    // --- Event Listeners ---

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        String ip = event.getAddress() != null ? event.getAddress().getHostAddress() : "";
        if (!ip.isEmpty()) {
            PunishmentManager.Entry ipBan = punishments.getIpBan(ip);
            if (ipBan != null) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, formatBanScreen(ipBan, "IP BANNED"));
                return;
            }
        }
        PunishmentManager.Entry ban = punishments.getActiveBan(event.getName());
        if (ban != null) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, formatBanScreen(ban, "BANNED"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> extras.touchActivity(p));
        String plainMsg = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (suite.isStaffChatToggled(p.getUniqueId()) && p.hasPermission("crimsonessentials.admin")) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () -> suite.sendStaffChat(p, plainMsg));
            return;
        }
        PunishmentManager.Entry mute = punishments.getActiveMute(p.getName());
        if (mute != null) {
            event.setCancelled(true);
            p.sendMessage(msgRaw("&#FF1E42You are muted! &8(&7" + PunishmentManager.formatRemaining(mute.expiresAtMs()) + "&8) &7Reason: &f" + mute.reason()));
            return;
        }
        if (suite.isChatBlocked(p, plainMsg)) {
            event.setCancelled(true);
            return;
        }
        String senderKey = p.getName().toLowerCase();
        event.viewers().removeIf(audience -> {
            if (audience instanceof Player viewer) {
                Set<String> set = ignoredPlayers.get(viewer.getUniqueId());
                return set != null && set.contains(senderKey);
            }
            return false;
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (p.hasPermission("crimsonessentials.admin")) return;
        String baseCmd = event.getMessage().toLowerCase().split(" ")[0];
        if (suite.isFrozen(p.getUniqueId())) {
            if (!baseCmd.equals("/login") && !baseCmd.equals("/log") && !baseCmd.equals("/register") && !baseCmd.equals("/reg") && !baseCmd.equals("/msg") && !baseCmd.equals("/r")) {
                event.setCancelled(true);
                p.sendMessage(msgRaw("&#FF1E42You are frozen! Stay calm and wait for staff."));
                return;
            }
        }
        if (suite.isCommandDisabledInWorld(p, baseCmd)) {
            event.setCancelled(true);
            p.sendMessage(msgRaw("&#FF6B35That command is disabled in this world."));
            return;
        }
        PunishmentManager.Entry jail = punishments.getActiveJail(p.getName());
        if (jail != null) {
            String base = event.getMessage().toLowerCase().split(" ")[0];
            if (!base.equals("/login") && !base.equals("/log") && !base.equals("/register") && !base.equals("/reg")) {
                event.setCancelled(true);
                p.sendMessage(msgRaw("&#FF1E42You are jailed! &8(&7" + PunishmentManager.formatRemaining(jail.expiresAtMs()) + "&8)"));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!event.getPlayer().hasPermission("crimsonessentials.admin") && punishments.getActiveJail(event.getPlayer().getName()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!event.getPlayer().hasPermission("crimsonessentials.admin") && punishments.getActiveJail(event.getPlayer().getName()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joining = event.getPlayer();
        store.setLastSeen(joining.getName(), System.currentTimeMillis());
        db.syncSeenAsync(joining.getName(), System.currentTimeMillis());
        offlineInvs.applyPendingOnJoin(joining);
        extras.touchActivity(joining);
        if (getConfig().getBoolean("join-quit.enabled", true)) {
            event.joinMessage(ColorUtil.color(getConfig().getString("join-quit.join-message", "&#38D399+ &7{player}").replace("{player}", joining.getName())));
        }
        if (joining.getAddress() != null && joining.getAddress().getAddress() != null) {
            List<String> alts = store.recordIpAndGetAlts(joining.getName(), joining.getAddress().getAddress().getHostAddress());
            if (!alts.isEmpty()) {
                Component alert = msgRaw("&#FF6B35[ALT] &#FFB800" + joining.getName() + " &7shares IP with: &#FF1E42" + String.join("&7, &#FF1E42", alts));
                for (Player o : Bukkit.getOnlinePlayers()) if (o.hasPermission("crimsonessentials.admin")) o.sendMessage(alert);
            }
        }
        if (getConfig().getBoolean("first-join.enabled", true) && store.markFirstJoinIfNew(joining.getUniqueId())) {
            String bc = getConfig().getString("first-join.broadcast", "");
            if (!bc.isBlank()) Bukkit.getServer().sendMessage(ColorUtil.color(bc.replace("{player}", joining.getName())));
            String fjKit = getConfig().getString("first-join.kit", "");
            if (!fjKit.isBlank() && kits.exists(fjKit.toLowerCase())) {
                kits.giveKit(joining, fjKit.toLowerCase());
            }
        }
        int mailCount = store.getMail(joining.getName()).size();
        if (mailCount > 0) joining.sendMessage(msgRaw("&#38D399You have &#FFB800" + mailCount + " &7mail message(s). Use &#FFB800/mail read&7."));
        if (!joining.hasPermission("crimsonessentials.admin")) {
            for (UUID vId : vanishedPlayers) {
                Player vanished = Bukkit.getPlayer(vId);
                if (vanished != null) joining.hidePlayer(this, vanished);
            }
        }
        PunishmentManager.Entry jail = punishments.getActiveJail(joining.getName());
        if (jail != null) {
            Location jailLoc = store.getJail();
            if (jailLoc != null) joining.teleport(jailLoc);
            joining.sendMessage(msgRaw("&#FF1E42You are currently jailed &8(&#FFB800" + PunishmentManager.formatRemaining(jail.expiresAtMs()) + "&8) &7— &f" + jail.reason()));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UUID uuid = p.getUniqueId();
        store.setLastSeen(p.getName(), System.currentTimeMillis());
        db.syncSeenAsync(p.getName(), System.currentTimeMillis());
        offlineInvs.saveSnapshot(p);
        if (getConfig().getBoolean("join-quit.enabled", true)) {
            event.quitMessage(ColorUtil.color(getConfig().getString("join-quit.quit-message", "&#FF1E42- &7{player}").replace("{player}", p.getName())));
        }
        tpaRequests.remove(uuid); lastMessenger.remove(uuid);
        godPlayers.remove(uuid); vanishedPlayers.remove(uuid);
        afkPlayers.remove(uuid); socialSpy.remove(uuid);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && godPlayers.contains(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        backLocations.put(event.getEntity().getUniqueId(), event.getEntity().getLocation().clone());
        if (getConfig().getBoolean("join-quit.enabled", true) && event.deathMessage() != null) {
            String plain = PlainTextComponentSerializer.plainText().serialize(event.deathMessage());
            event.deathMessage(ColorUtil.color(getConfig().getString("join-quit.death-message", "&#FF6B35☠ &7{death}").replace("{death}", plain)));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND || event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN) {
            backLocations.put(event.getPlayer().getUniqueId(), event.getFrom().clone());
        }
    }

    private Component formatBanScreen(PunishmentManager.Entry ban, String label) {
        return ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ ʀɪꜰᴛ — " + label + " ✦\n\n&7Reason: &f" + ban.reason() +
                "\n&7Duration: &#FFB800" + PunishmentManager.formatRemaining(ban.expiresAtMs()) +
                "\n&7Staff: &#FF6B35" + ban.staff() + "\n\n&7Appeal at &#38D399https://crimson-rift.vercel.app/support");
    }

    private String prefix() { return getConfig().getString("messages.prefix", "&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &r"); }
    private Component msg(String key) { return ColorUtil.color(prefix() + getConfig().getString("messages." + key, "")); }
    private Component msgRaw(String text) { return ColorUtil.color(prefix() + text); }
    private Component msgReplace(String key, String target, String repl) { return ColorUtil.color((prefix() + getConfig().getString("messages." + key, "")).replace(target, repl)); }
    private boolean requireAdmin(CommandSender sender) { if (!sender.hasPermission("crimsonessentials.admin")) { sender.sendMessage(msg("no-permission")); return false; } return true; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase();
        switch (cmd) {
            case "ereload" -> { if (!requireAdmin(sender)) return true; reloadConfig(); store.reload(); punishments.reload(); economy.reload(); kits.reload(); auctions.reload(); offlineInvs.reload(); proxy.reload(); db.init(); sender.sendMessage(msg("reloaded")); return true; }
            case "broadcast" -> { if (requireAdmin(sender) && args.length >= 1) { String bcText = String.join(" ", args); Bukkit.getServer().sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴀɴɴᴏᴜɴᴄᴇᴍᴇɴᴛ &8» &f" + bcText)); proxy.broadcastCrossServer("bc", bcText); } else if (args.length < 1) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/bc <message>")); } return true; }
            case "kick" -> { handleKick(sender, args); return true; }
            case "ban" -> { handleBan(sender, args, false); return true; }
            case "tempban" -> { handleBan(sender, args, true); return true; }
            case "unban" -> { handleUnban(sender, args); return true; }
            case "banip" -> { handleBanIp(sender, args); return true; }
            case "unbanip" -> { handleUnbanIp(sender, args); return true; }
            case "mute" -> { handleMute(sender, args, false); return true; }
            case "tempmute" -> { handleMute(sender, args, true); return true; }
            case "unmute" -> { handleUnmute(sender, args); return true; }
            case "jail" -> { handleJail(sender, args); return true; }
            case "unjail" -> { handleUnjail(sender, args); return true; }
            case "warn" -> { handleWarn(sender, args); return true; }
            case "warnings" -> { handleWarnings(sender, args); return true; }
            case "seen" -> { handleSeen(sender, args); return true; }
            case "baltop" -> { handleBaltop(sender); return true; }
            case "eco" -> { handleEco(sender, args); return true; }
            case "whois" -> { handleWhois(sender, args); return true; }
            case "bal" -> { if (!(sender instanceof Player) && args.length < 1) { sender.sendMessage("Usage: /bal <player>"); return true; } handleBal(sender, args); return true; }
            case "sc" -> { suite.handleStaffChat(sender, args); return true; }
            case "clearchat" -> { suite.handleClearChat(sender); return true; }
            case "mutechat" -> { suite.handleMuteChat(sender); return true; }
            case "reports" -> { suite.handleReports(sender, args); return true; }
            case "freeze" -> { suite.handleFreeze(sender, args); return true; }
            case "tempbanip" -> { handleTempBanIp(sender, args); return true; }
            case "clearwarnings" -> { handleClearWarnings(sender, args); return true; }
            case "give" -> { suite.handleGive(sender, args); return true; }
            case "ext" -> { suite.handleExt(sender, args); return true; }
            case "burn" -> { suite.handleBurn(sender, args); return true; }
            case "sudo" -> { suite.handleSudo(sender, args); return true; }
        }
        if (!(sender instanceof Player player)) { sender.sendMessage("This command can only be used in-game."); return true; }

        switch (cmd) {
            case "tpa" -> handleTpa(player, args);
            case "tpaccept" -> handleTpAccept(player);
            case "tpdeny" -> handleTpDeny(player);
            case "tphere" -> handleTpHere(player, args);
            case "tp" -> handleTp(player, args);
            case "tpall" -> handleTpAll(player);
            case "rtp" -> extras.runRandomTeleport(player);
            case "top" -> handleTop(player);
            case "jump" -> handleJump(player);
            case "near" -> handleNear(player, args);
            case "lobby" -> handleLobby(player, true);
            case "spawn" -> handleSpawn(player);
            case "setspawn" -> { if (requireAdmin(player)) { store.setSpawn(player.getLocation()); player.sendMessage(msg("spawn-set")); } }
            case "setjail" -> { if (requireAdmin(player)) { store.setJail(player.getLocation()); player.sendMessage(msgRaw("&#38D399Jail location saved!")); } }
            case "sethome" -> handleSetHome(player, args);
            case "home" -> handleHome(player, args);
            case "delhome" -> handleDelHome(player, args);
            case "homes" -> handleListHomes(player);
            case "warp" -> handleWarp(player, args);
            case "setwarp" -> handleSetWarp(player, args);
            case "delwarp" -> handleDelWarp(player, args);
            case "warps" -> handleListWarps(player);
            case "back" -> handleBack(player);
            case "pay" -> handlePay(player, args);
            case "sell" -> handleSell(player);
            case "ah" -> auctions.handleCommand(player, args);
            case "server" -> { if (args.length < 1) player.sendMessage(msgRaw("&7Usage: &#FFB800/server <name>")); else proxy.sendPlayerToServer(player, args[0]); }
            case "website" -> suite.handleWebsiteLink(player, "website", "Crimson Rift Website");
            case "discord" -> suite.handleWebsiteLink(player, "discord", "Crimson Rift Discord");
            case "vote" -> suite.handleWebsiteLink(player, "vote", "Crimson Rift Vote");
            case "kit" -> handleKit(player, args);
            case "kits" -> handleListKits(player);
            case "createkit" -> handleCreateKit(player, args);
            case "delkit" -> handleDelKit(player, args);
            case "fly" -> handleFly(player, args);
            case "heal" -> handleHeal(player, args);
            case "feed" -> handleFeed(player, args);
            case "gm" -> handleGm(player, args);
            case "speed" -> handleSpeed(player, args);
            case "enderchest" -> player.openInventory(player.getEnderChest());
            case "workbench" -> player.openWorkbench(null, true);
            case "trash" -> player.openInventory(Bukkit.createInventory(player, 27, ColorUtil.color("&#FF1E42&l✦ ᴛʀᴀꜱʜ ᴅɪꜱᴘᴏꜱᴀʟ ✦")));
            case "fix" -> handleFix(player);
            case "itemname" -> handleItemName(player, args);
            case "lore" -> handleLore(player, args);
            case "msg" -> handleMsg(player, args);
            case "r" -> handleReply(player, args);
            case "ignore" -> handleIgnore(player, args);
            case "socialspy" -> handleSocialSpy(player);
            case "god" -> handleGod(player, args);
            case "vanish" -> handleVanish(player);
            case "invsee" -> handleInvsee(player, args);
            case "clear" -> handleClear(player, args);
            case "hat" -> handleHat(player);
            case "afk" -> setAfk(player, !isAfk(player.getUniqueId()));
            case "nick" -> handleNick(player, args);
            case "suicide" -> player.setHealth(0.0);
            case "ping" -> handlePing(player, args);
            case "playtime" -> handlePlaytime(player, args);
            case "ptime" -> handlePtime(player, args);
            case "pweather" -> suite.handlePweather(player, args);
            case "warpsgui" -> suite.openWarpsGui(player);
            case "kitsgui" -> suite.openKitsGui(player);
            case "baltopgui" -> suite.openBaltopGui(player);
            case "trade" -> suite.handleTrade(player, args);
            case "tradeaccept" -> suite.handleTradeAccept(player);
            case "mail" -> suite.handleMail(player, args);
            case "report" -> suite.handleReport(player, args);
            case "ecsee" -> { if (!requireAdmin(player) || args.length < 1) break; Player t = Bukkit.getPlayerExact(args[0]); if (t != null) player.openInventory(t.getEnderChest()); else if (!offlineInvs.openOffline(player, args[0], true)) player.sendMessage(msgRaw("&#FF1E42No saved enderchest snapshot for &#FFB800" + args[0] + "&7.")); }
            case "anvil" -> player.openAnvil(null, true);
            case "loom" -> player.openLoom(null, true);
            case "smithing" -> player.openSmithingTable(null, true);
            case "condense" -> suite.handleCondense(player);
            case "skull" -> suite.handleSkull(player, args);
            case "enchant" -> suite.handleEnchant(player, args);
        }
        return true;
    }

    // --- New v2.5.0 Handlers ---

    private void handleTop(Player p) {
        if (!requireAdmin(p)) return;
        Block b = p.getWorld().getHighestBlockAt(p.getLocation());
        p.teleport(b.getLocation().add(0.5, 1.0, 0.5));
        p.sendMessage(msgRaw("&#38D399Teleported to top!"));
    }

    private void handleJump(Player p) {
        if (!requireAdmin(p)) return;
        Block b = p.getTargetBlockExact(60);
        if (b == null) { p.sendMessage(msgRaw("&#FF1E42No block in sight.")); return; }
        Location loc = b.getLocation().add(0.5, 1.0, 0.5);
        loc.setDirection(p.getLocation().getDirection());
        p.teleport(loc);
        p.sendMessage(msgRaw("&#38D399Jumped!"));
    }

    private void handleNear(Player p, String[] args) {
        int r = 100;
        if (args.length >= 1) { try { r = Math.min(500, Math.max(10, Integer.parseInt(args[0]))); } catch (NumberFormatException ignored) {} }
        List<String> found = new ArrayList<>();
        for (Player other : p.getWorld().getPlayers()) {
            if (other.equals(p) || vanishedPlayers.contains(other.getUniqueId())) continue;
            double dist = p.getLocation().distance(other.getLocation());
            if (dist <= r) found.add("&#FFB800" + other.getName() + " &8(&7" + (int) dist + "m&8)");
        }
        p.sendMessage(msgRaw("&7Nearby (" + r + "m): " + (found.isEmpty() ? "&7None" : String.join("&7, ", found))));
    }

    private void handleSell(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(msgRaw("&#FF1E42Hold an item to sell.")); return; }
        String key = "sell-prices." + hand.getType().name();
        if (!getConfig().contains(key)) { p.sendMessage(msgRaw("&#FF1E42That item cannot be sold.")); return; }
        double unit = getConfig().getDouble(key, 0.0);
        int qty = hand.getAmount();
        double total = unit * qty;
        economy.deposit(p.getName(), total);
        p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        p.sendMessage(msgRaw("&#38D399Sold &#FFB800" + qty + "x " + hand.getType().name() + " &7for &#38D399" + economy.format(total) + "&7!"));
    }

    private void handleItemName(Player p, String[] args) {
        if (!requireAdmin(p)) return;
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/itemname <name>")); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(msgRaw("&#FF1E42Hold an item first.")); return; }
        ItemMeta meta = hand.getItemMeta();
        meta.displayName(ColorUtil.color(String.join(" ", args)));
        hand.setItemMeta(meta);
        p.sendMessage(msgRaw("&#38D399Item renamed!"));
    }

    private void handleLore(Player p, String[] args) {
        if (!requireAdmin(p)) return;
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/lore <line1 | line2>")); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { p.sendMessage(msgRaw("&#FF1E42Hold an item first.")); return; }
        ItemMeta meta = hand.getItemMeta();
        List<Component> lines = new ArrayList<>();
        for (String part : String.join(" ", args).split("\\|")) lines.add(ColorUtil.color(part.trim()));
        meta.lore(lines);
        hand.setItemMeta(meta);
        p.sendMessage(msgRaw("&#38D399Item lore updated!"));
    }

    private void handlePlaytime(Player sender, String[] args) {
        Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : sender;
        if (t == null) { sender.sendMessage(msg("player-not-found")); return; }
        long ticks = t.getStatistic(Statistic.PLAY_ONE_MINUTE);
        long totalSec = ticks / 20L;
        long hrs = totalSec / 3600;
        long mins = (totalSec % 3600) / 60;
        sender.sendMessage(msgRaw("&#FFB800" + t.getName() + "&7's playtime: &#38D399" + hrs + "h " + mins + "m"));
    }

    // --- Core Teleport, Economy, Kits, Moderation ---

    private void handleBal(CommandSender sender, String[] args) { String name = args.length >= 1 ? args[0] : sender.getName(); sender.sendMessage(msgRaw("&#FFB800" + name + "&7's balance: &#38D399" + economy.format(economy.getBalance(name)))); }

    private void handlePay(Player p, String[] args) {
        if (args.length < 2) { p.sendMessage(msgRaw("&7Usage: &#FFB800/pay <player> <amount>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]);
        if (t == null) { p.sendMessage(msg("player-not-found")); return; }
        if (t.equals(p)) { p.sendMessage(msgRaw("&#FF1E42You cannot pay yourself.")); return; }
        double amt;
        try { amt = Double.parseDouble(args[1]); } catch (NumberFormatException e) { p.sendMessage(msgRaw("&#FF1E42Invalid amount.")); return; }
        if (amt <= 0 || !economy.withdraw(p.getName(), amt)) { p.sendMessage(msgRaw("&#FF1E42Insufficient balance!")); return; }
        economy.deposit(t.getName(), amt);
        p.sendMessage(msgRaw("&#38D399Paid &#FFB800" + economy.format(amt) + " &7to &#FFFFFF" + t.getName()));
        t.sendMessage(msgRaw("&#38D399Received &#FFB800" + economy.format(amt) + " &7from &#FFFFFF" + p.getName()));
    }

    private void handleEco(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) return;
        if (args.length < 3) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/eco <give|take|set> <player> <amount>")); return; }
        double amt;
        try { amt = Double.parseDouble(args[2]); } catch (NumberFormatException e) { sender.sendMessage(msgRaw("&#FF1E42Invalid amount.")); return; }
        if (amt < 0) { sender.sendMessage(msgRaw("&#FF1E42Amount must be positive.")); return; }
        switch (args[0].toLowerCase()) {
            case "give" -> economy.deposit(args[1], amt);
            case "take" -> economy.setBalance(args[1], Math.max(0, economy.getBalance(args[1]) - amt));
            case "set" -> economy.setBalance(args[1], amt);
            default -> { sender.sendMessage(msgRaw("&7Usage: &#FFB800/eco <give|take|set> <player> <amount>")); return; }
        }
        sender.sendMessage(msgRaw("&#38D399Updated &#FFB800" + args[1] + "&7's balance → &#38D399" + economy.format(economy.getBalance(args[1]))));
    }

    private void handleBaltop(CommandSender sender) {
        var top = economy.getTopBalances(10);
        if (top.isEmpty()) { sender.sendMessage(msgRaw("&7No economy records yet.")); return; }
        sender.sendMessage(msgRaw("&#FFB800&l✦ Top Balances ✦"));
        for (int i = 0; i < top.size(); i++) sender.sendMessage(ColorUtil.color("&#FF6B35#" + (i + 1) + " &f" + top.get(i).getKey() + " &8— &#38D399" + economy.format(top.get(i).getValue())));
    }

    private void handleKit(Player p, String[] args) {
        if (args.length < 1) { handleListKits(p); return; }
        String name = args[0].toLowerCase();
        if (!kits.exists(name)) { p.sendMessage(msgRaw("&#FF1E42Kit not found: &#FFB800" + name)); return; }
        long rem = kits.getRemainingCooldownSeconds(p.getUniqueId(), name);
        if (rem > 0 && !p.hasPermission("crimsonessentials.admin")) { p.sendMessage(msgRaw("&#FF6B35Kit &#FFB800" + name + " &7cooldown: &#FF1E42" + rem + "s")); return; }
        kits.giveKit(p, name);
        p.sendMessage(msgRaw("&#38D399Claimed kit &#FFB800" + name + "&7!"));
    }

    private void handleListKits(Player p) { Set<String> names = kits.getKitNames(); p.sendMessage(msgRaw("&7Kits: " + (names.isEmpty() ? "&7None" : "&#FFB800" + String.join("&7, &#FFB800", names)))); }
    private void handleCreateKit(Player p, String[] args) { if (!requireAdmin(p)) return; if (args.length < 2) { p.sendMessage(msgRaw("&7Usage: &#FFB800/createkit <name> <cooldown_seconds>")); return; } try { int cd = Integer.parseInt(args[1]); kits.createKit(args[0], cd, p); p.sendMessage(msgRaw("&#38D399Saved kit &#FFB800" + args[0].toLowerCase())); } catch (NumberFormatException e) { p.sendMessage(msgRaw("&#FF1E42Invalid cooldown.")); } }
    private void handleDelKit(Player p, String[] args) { if (!requireAdmin(p)) return; if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/delkit <name>")); return; } p.sendMessage(kits.deleteKit(args[0]) ? msgRaw("&#FF6B35Deleted kit &#FFB800" + args[0].toLowerCase()) : msgRaw("&#FF1E42Kit not found.")); }

    private void handleBan(CommandSender s, String[] args, boolean temp) {
        if (!requireAdmin(s)) return;
        if (args.length < (temp ? 2 : 1)) { s.sendMessage(msgRaw("&7Usage: &#FFB800/" + (temp ? "tempban <player> <duration> [reason]" : "ban <player> [reason]"))); return; }
        long exp = 0L; int idx = 1;
        if (temp) { long dur = PunishmentManager.parseDurationMs(args[1]); if (dur <= 0L) { s.sendMessage(msgRaw("&#FF1E42Invalid duration.")); return; } exp = System.currentTimeMillis() + dur; idx = 2; }
        String reason = args.length > idx ? String.join(" ", Arrays.copyOfRange(args, idx, args.length)) : "Broken server rules.";
        punishments.setBan(args[0], reason, s.getName(), exp);
        String rem = PunishmentManager.formatRemaining(exp);
        Player on = Bukkit.getPlayerExact(args[0]);
        if (on != null) on.kick(formatBanScreen(new PunishmentManager.Entry(on.getName(), reason, s.getName(), exp), "BANNED"));
        Bukkit.getServer().sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FFB800" + args[0] + " &7was banned &8(&#FF6B35" + rem + "&8) &7— &f" + reason));
        DiscordLogger.send(this, "Player Banned", "**Player:** " + args[0] + "\n**Duration:** " + rem + "\n**Staff:** " + s.getName() + "\n**Reason:** " + reason, 0xFF1E42);
    }

    private void handleUnban(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; s.sendMessage(punishments.unban(args[0]) ? msgRaw("&#38D399Unbanned &#FFB800" + args[0]) : msgRaw("&#FF1E42No active ban.")); }

    private void handleBanIp(CommandSender s, String[] args) {
        if (!requireAdmin(s)) return; if (args.length < 1) return;
        String ip = args[0];
        Player on = Bukkit.getPlayerExact(args[0]);
        if (on != null && on.getAddress() != null && on.getAddress().getAddress() != null) ip = on.getAddress().getAddress().getHostAddress();
        String reason = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "IP Banned.";
        punishments.setIpBan(ip, reason, s.getName());
        if (on != null) on.kick(formatBanScreen(new PunishmentManager.Entry(on.getName(), reason, s.getName(), 0L), "IP BANNED"));
        s.sendMessage(msgRaw("&#38D399IP-Banned &#FFB800" + ip));
        DiscordLogger.send(this, "IP Banned", "**Target:** " + args[0] + "\n**Staff:** " + s.getName() + "\n**Reason:** " + reason, 0xFF1E42);
    }

    private void handleUnbanIp(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; s.sendMessage(punishments.unbanIp(args[0]) ? msgRaw("&#38D399Unbanned IP &#FFB800" + args[0]) : msgRaw("&#FF1E42Not found.")); }

    private void handleMute(CommandSender s, String[] args, boolean temp) {
        if (!requireAdmin(s)) return;
        if (args.length < (temp ? 2 : 1)) { s.sendMessage(msgRaw("&7Usage: &#FFB800/" + (temp ? "tempmute <player> <duration> [reason]" : "mute <player> [reason]"))); return; }
        long exp = 0L; int idx = 1;
        if (temp) { long dur = PunishmentManager.parseDurationMs(args[1]); if (dur <= 0L) { s.sendMessage(msgRaw("&#FF1E42Invalid duration.")); return; } exp = System.currentTimeMillis() + dur; idx = 2; }
        String reason = args.length > idx ? String.join(" ", Arrays.copyOfRange(args, idx, args.length)) : "Chat violation.";
        punishments.setMute(args[0], reason, s.getName(), exp);
        String rem = PunishmentManager.formatRemaining(exp);
        Player on = Bukkit.getPlayerExact(args[0]);
        if (on != null) on.sendMessage(msgRaw("&#FF1E42You have been muted &8(&#FFB800" + rem + "&8)&7! Reason: &f" + reason));
        s.sendMessage(msgRaw("&#38D399Muted &#FFB800" + args[0] + " &8(&#FF6B35" + rem + "&8)"));
        DiscordLogger.send(this, "Player Muted", "**Player:** " + args[0] + "\n**Duration:** " + rem + "\n**Staff:** " + s.getName() + "\n**Reason:** " + reason, 0xFF6B35);
    }

    private void handleUnmute(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; if (punishments.unmute(args[0])) { Player on = Bukkit.getPlayerExact(args[0]); if (on != null) on.sendMessage(msgRaw("&#38D399Unmuted!")); s.sendMessage(msgRaw("&#38D399Unmuted &#FFB800" + args[0])); } else s.sendMessage(msgRaw("&#FF1E42Not muted.")); }

    private void handleJail(CommandSender s, String[] args) {
        if (!requireAdmin(s)) return; if (args.length < 1) return;
        Location jailLoc = store.getJail(); if (jailLoc == null) { s.sendMessage(msgRaw("&#FF1E42Set jail first with /setjail.")); return; }
        long exp = 0L; int idx = 1;
        if (args.length >= 2) { long d = PunishmentManager.parseDurationMs(args[1]); if (d > 0L) { exp = System.currentTimeMillis() + d; idx = 2; } }
        String reason = args.length > idx ? String.join(" ", Arrays.copyOfRange(args, idx, args.length)) : "Jailed.";
        punishments.setJail(args[0], reason, s.getName(), exp);
        Player on = Bukkit.getPlayerExact(args[0]);
        if (on != null) { on.teleport(jailLoc); on.sendMessage(msgRaw("&#FF1E42You have been jailed &8(&#FFB800" + PunishmentManager.formatRemaining(exp) + "&8)&7!")); }
        s.sendMessage(msgRaw("&#38D399Jailed &#FFB800" + args[0]));
        DiscordLogger.send(this, "Player Jailed", "**Player:** " + args[0] + "\n**Staff:** " + s.getName() + "\n**Reason:** " + reason, 0xFFB800);
    }

    private void handleUnjail(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; if (punishments.unjail(args[0])) { Player on = Bukkit.getPlayerExact(args[0]); if (on != null) handleLobby(on, false); s.sendMessage(msgRaw("&#38D399Unjailed &#FFB800" + args[0])); } else s.sendMessage(msgRaw("&#FF1E42Not jailed.")); }

    private void handleWarn(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; String reason = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "Rule violation."; int c = punishments.addWarning(args[0], reason, s.getName()); Player on = Bukkit.getPlayerExact(args[0]); if (on != null) on.sendMessage(msgRaw("&#FF6B35Warning (#" + c + "): &f" + reason)); s.sendMessage(msgRaw("&#38D399Warned &#FFB800" + args[0] + " &8(#" + c + ")")); DiscordLogger.send(this, "Player Warned", "**Player:** " + args[0] + "\n**Staff:** " + s.getName() + "\n**Reason:** " + reason, 0xFFB800); }
    private void handleWarnings(CommandSender s, String[] args) { if (!requireAdmin(s)) return; if (args.length < 1) return; List<String> list = punishments.getWarnings(args[0]); if (list.isEmpty()) { s.sendMessage(msgRaw("&7No warnings.")); return; } for (int i = 0; i < list.size(); i++) s.sendMessage(ColorUtil.color("&#FFB800" + (i + 1) + ". &7" + list.get(i))); }

    private void handleWhois(CommandSender s, String[] args) {
        if (!requireAdmin(s)) return; if (args.length < 1) return;
        Player t = Bukkit.getPlayerExact(args[0]); if (t == null) { s.sendMessage(msg("player-not-found")); return; }
        String ip = t.getAddress() != null && t.getAddress().getAddress() != null ? t.getAddress().getAddress().getHostAddress() : "?";
        s.sendMessage(msgRaw("&#FF1E42&l✦ Whois: &#FFB800" + t.getName() + " &8| &7Bal: &#38D399" + economy.format(economy.getBalance(t.getName())) + " &8| &7IP: &#A0A0B0" + ip));
        s.sendMessage(ColorUtil.color("&7World: &f" + t.getWorld().getName() + " &8| &7GM: &f" + t.getGameMode().name() + " &8| &7Ping: &#38D399" + t.getPing() + "ms &8| &7Homes: " + store.getHomes(t.getUniqueId()).size() + "/" + extras.getMaxHomes(t)));
    }

    private void handleTpa(Player p, String[] args) {
        if (args.length < 1) { p.sendMessage(msgRaw("&7Usage: &#FFB800/tpa <player>")); return; }
        Player t = Bukkit.getPlayerExact(args[0]); if (t == null) { p.sendMessage(msg("player-not-found")); return; }
        if (t.equals(p)) { p.sendMessage(msg("tpa-self")); return; }
        tpaRequests.put(t.getUniqueId(), new TpaRequest(p.getUniqueId(), System.currentTimeMillis() + Math.max(10, getConfig().getInt("settings.tpa-timeout-seconds", 60)) * 1000L));
        p.sendMessage(msgReplace("tpa-sent", "{player}", t.getName()));
        t.sendMessage(ColorUtil.color(prefix() + "&#FFB800" + p.getName() + " &7→ you: ")
                .append(ColorUtil.color("&#38D399&l[ACCEPT]").clickEvent(ClickEvent.runCommand("/tpaccept")).hoverEvent(HoverEvent.showText(ColorUtil.color("&#38D399Accept"))))
                .append(Component.text(" "))
                .append(ColorUtil.color("&#FF1E42&l[DENY]").clickEvent(ClickEvent.runCommand("/tpdeny")).hoverEvent(HoverEvent.showText(ColorUtil.color("&#FF1E42Deny")))));
    }

    private void handleTpAccept(Player t) { TpaRequest r = tpaRequests.remove(t.getUniqueId()); if (r == null) { t.sendMessage(msg("tpa-none")); return; } if (System.currentTimeMillis() > r.expiresAtMs()) { t.sendMessage(msg("tpa-expired")); return; } Player req = Bukkit.getPlayer(r.requester()); if (req == null || !req.isOnline()) { t.sendMessage(msg("player-not-found")); return; } extras.teleportWithWarmup(req, t.getLocation(), msg("tpa-accepted")); t.sendMessage(msg("tpa-accepted")); }
    private void handleTpDeny(Player t) { TpaRequest r = tpaRequests.remove(t.getUniqueId()); if (r == null) { t.sendMessage(msg("tpa-none")); return; } t.sendMessage(msg("tpa-denied")); Player req = Bukkit.getPlayer(r.requester()); if (req != null) req.sendMessage(msg("tpa-denied")); }
    private void handleTpHere(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; Player t = Bukkit.getPlayerExact(args[0]); if (t != null) t.teleport(p.getLocation()); }
    private void handleTpAll(Player p) { if (!requireAdmin(p)) return; for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p)) o.teleport(p.getLocation()); p.sendMessage(msgRaw("&#38D399Teleported everyone to you!")); }
    private void handleTp(Player p, String[] args) { if (!requireAdmin(p)) return; if (args.length == 1) { Player d = Bukkit.getPlayerExact(args[0]); if (d != null) p.teleport(d.getLocation()); } else if (args.length >= 2) { Player a = Bukkit.getPlayerExact(args[0]); Player b = Bukkit.getPlayerExact(args[1]); if (a != null && b != null) a.teleport(b.getLocation()); } }

    private void handleLobby(Player p, boolean useWarmup) {
        World l = Bukkit.getWorld(getConfig().getString("settings.lobby-world", "lobby"));
        if (l == null) { p.sendMessage(msg("lobby-missing")); return; }
        if (useWarmup) extras.teleportWithWarmup(p, l.getSpawnLocation(), msg("lobby-tp"));
        else { p.teleport(l.getSpawnLocation()); p.sendMessage(msg("lobby-tp")); }
    }

    private void handleSpawn(Player p) { Location s = store.getSpawn(); if (s != null) extras.teleportWithWarmup(p, s, msg("spawn-tp")); else handleLobby(p, true); }

    private void handleSetHome(Player p, String[] args) {
        String name = args.length >= 1 ? args[0].toLowerCase() : "home";
        Set<String> homes = store.getHomes(p.getUniqueId());
        int max = extras.getMaxHomes(p);
        if (!homes.contains(name) && homes.size() >= max) { p.sendMessage(msgReplace("home-limit", "{max}", String.valueOf(max))); return; }
        store.setHome(p.getUniqueId(), name, p.getLocation());
        p.sendMessage(msgReplace("home-set", "{name}", name));
    }

    private void handleHome(Player p, String[] args) { String name = args.length >= 1 ? args[0].toLowerCase() : "home"; Location l = store.getHome(p.getUniqueId(), name); if (l == null) { p.sendMessage(msgReplace("home-missing", "{name}", name)); return; } extras.teleportWithWarmup(p, l, msgReplace("home-tp", "{name}", name)); }
    private void handleDelHome(Player p, String[] args) { if (args.length < 1) return; String n = args[0].toLowerCase(); p.sendMessage(store.deleteHome(p.getUniqueId(), n) ? msgReplace("home-deleted", "{name}", n) : msgReplace("home-missing", "{name}", n)); }
    private void handleListHomes(Player p) { Set<String> h = store.getHomes(p.getUniqueId()); p.sendMessage(msgRaw("&7Homes (" + h.size() + "/" + extras.getMaxHomes(p) + "): " + (h.isEmpty() ? "&7None" : "&#FFB800" + String.join("&7, &#FFB800", h)))); }
    private void handleWarp(Player p, String[] args) { if (args.length < 1) { handleListWarps(p); return; } String n = args[0].toLowerCase(); Location l = store.getWarp(n); if (l == null) { p.sendMessage(msgReplace("warp-missing", "{name}", n)); return; } extras.teleportWithWarmup(p, l, msgReplace("warp-tp", "{name}", n)); }
    private void handleSetWarp(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; store.setWarp(args[0].toLowerCase(), p.getLocation()); p.sendMessage(msgReplace("warp-set", "{name}", args[0].toLowerCase())); }
    private void handleDelWarp(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; p.sendMessage(store.deleteWarp(args[0].toLowerCase()) ? msgReplace("warp-deleted", "{name}", args[0].toLowerCase()) : msgReplace("warp-missing", "{name}", args[0].toLowerCase())); }
    private void handleListWarps(Player p) { Set<String> w = store.getWarps(); p.sendMessage(msgRaw("&7Warps: " + (w.isEmpty() ? "&7None" : "&#FFB800" + String.join("&7, &#FFB800", w)))); }
    private void handleBack(Player p) { Location b = backLocations.get(p.getUniqueId()); if (b == null || b.getWorld() == null) { p.sendMessage(msg("back-none")); return; } extras.teleportWithWarmup(p, b, msg("back-tp")); }

    private void handleFly(Player p, String[] args) { if (!requireAdmin(p)) return; Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t == null) return; boolean on = !t.getAllowFlight(); t.setAllowFlight(on); t.setFlying(on); t.sendMessage(msgRaw("&7Flight " + (on ? "&#38D399ENABLED" : "&#FF1E42DISABLED"))); }
    private void handleHeal(Player p, String[] args) { if (!requireAdmin(p)) return; Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t == null) return; var a = t.getAttribute(Attribute.MAX_HEALTH); t.setHealth(a != null ? a.getValue() : 20.0); t.setFoodLevel(20); t.setSaturation(20f); t.setFireTicks(0); t.sendMessage(msgRaw("&#38D399Healed!")); }
    private void handleFeed(Player p, String[] args) { if (!requireAdmin(p)) return; Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t == null) return; t.setFoodLevel(20); t.setSaturation(20f); t.sendMessage(msgRaw("&#38D399Hunger restored!")); }
    private void handleGm(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; GameMode gm = switch (args[0].toLowerCase()) { case "s", "0", "survival" -> GameMode.SURVIVAL; case "c", "1", "creative" -> GameMode.CREATIVE; case "a", "2", "adventure" -> GameMode.ADVENTURE; case "sp", "3", "spectator" -> GameMode.SPECTATOR; default -> null; }; if (gm == null) return; Player t = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : p; if (t != null) { t.setGameMode(gm); t.sendMessage(msgRaw("&7Gamemode: &#FFB800" + gm.name())); } }
    private void handleSpeed(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; try { float v = Math.max(0f, Math.min(1f, Float.parseFloat(args[0]) / 10f)); if (p.isFlying()) p.setFlySpeed(v); else p.setWalkSpeed(v); p.sendMessage(msgRaw("&#38D399Speed updated.")); } catch (NumberFormatException ignored) {} }
    private void handleFix(Player p) { if (!requireAdmin(p)) return; ItemStack h = p.getInventory().getItemInMainHand(); if (!h.getType().isAir() && h.getItemMeta() instanceof Damageable d) { d.setDamage(0); h.setItemMeta(d); p.sendMessage(msgRaw("&#38D399Repaired!")); } }
    private void handleMsg(Player s, String[] args) { if (args.length < 2) return; Player t = Bukkit.getPlayerExact(args[0]); if (t == null) { s.sendMessage(msg("player-not-found")); return; } sendPm(s, t, String.join(" ", Arrays.copyOfRange(args, 1, args.length))); }
    private void handleReply(Player s, String[] args) { if (args.length < 1) return; UUID id = lastMessenger.get(s.getUniqueId()); Player t = id != null ? Bukkit.getPlayer(id) : null; if (t == null) { s.sendMessage(msg("player-not-found")); return; } sendPm(s, t, String.join(" ", args)); }

    private void sendPm(Player s, Player t, String message) {
        if (punishments.getActiveMute(s.getName()) != null) { s.sendMessage(msgRaw("&#FF1E42You are muted!")); return; }
        Set<String> ig = ignoredPlayers.get(t.getUniqueId());
        if (ig != null && ig.contains(s.getName().toLowerCase())) { s.sendMessage(msgRaw("&#FF1E42That player is ignoring you.")); return; }
        lastMessenger.put(s.getUniqueId(), t.getUniqueId()); lastMessenger.put(t.getUniqueId(), s.getUniqueId());
        s.sendMessage(ColorUtil.color("&#A0A0B0[&#FF6B35You &#88→ &#FFB800" + t.getName() + "&#A0A0B0] &f" + message));
        t.sendMessage(ColorUtil.color("&#A0A0B0[&#FFB800" + s.getName() + " &#88→ &#38D399You&#A0A0B0] &f" + message));
        for (UUID id : socialSpy) if (!id.equals(s.getUniqueId()) && !id.equals(t.getUniqueId())) { Player sp = Bukkit.getPlayer(id); if (sp != null) sp.sendMessage(ColorUtil.color("&#A0A0B0[SPY] " + s.getName() + " → " + t.getName() + ": &f" + message)); }
    }

    private void handleIgnore(Player p, String[] args) { if (args.length < 1) return; Set<String> set = ignoredPlayers.computeIfAbsent(p.getUniqueId(), k -> ConcurrentHashMap.newKeySet()); String k = args[0].toLowerCase(); p.sendMessage(set.add(k) ? msgRaw("&#FF6B35Ignoring &#FFB800" + args[0]) : msgRaw("&#38D399Unignored &#FFB800" + args[0])); }
    private void handleSocialSpy(Player p) { if (!requireAdmin(p)) return; boolean on = socialSpy.add(p.getUniqueId()); if (!on) socialSpy.remove(p.getUniqueId()); p.sendMessage(msgRaw("&7SocialSpy " + (on ? "&#38D399ON" : "&#FF1E42OFF"))); }
    private void handleGod(Player p, String[] args) { if (!requireAdmin(p)) return; Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t == null) return; boolean on = godPlayers.add(t.getUniqueId()); if (!on) godPlayers.remove(t.getUniqueId()); t.sendMessage(msgRaw("&7God " + (on ? "&#38D399ON" : "&#FF1E42OFF"))); }
    private void handleVanish(Player p) { if (!requireAdmin(p)) return; boolean on = vanishedPlayers.add(p.getUniqueId()); if (!on) vanishedPlayers.remove(p.getUniqueId()); for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p)) { if (on && !o.hasPermission("crimsonessentials.admin")) o.hidePlayer(this, p); else o.showPlayer(this, p); } p.sendMessage(msgRaw("&7Vanish " + (on ? "&#38D399ON" : "&#FF1E42OFF"))); }
    private void handleInvsee(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; Player t = Bukkit.getPlayerExact(args[0]); if (t != null) p.openInventory(t.getInventory()); else if (!offlineInvs.openOffline(p, args[0], false)) p.sendMessage(msgRaw("&#FF1E42No saved inventory snapshot for &#FFB800" + args[0] + "&7.")); }
    private void handleClear(Player p, String[] args) { if (!requireAdmin(p)) return; Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t != null) { t.getInventory().clear(); t.sendMessage(msgRaw("&#FF6B35Inventory cleared.")); } }
    private void handleKick(CommandSender s, String[] args) { if (!requireAdmin(s) || args.length < 1) return; Player t = Bukkit.getPlayerExact(args[0]); if (t == null) return; String r = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "Kicked."; t.kick(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ ʀɪꜰᴛ ✦\n\n&7" + r)); }
    private void handleHat(Player p) { ItemStack h = p.getInventory().getItemInMainHand(); if (h.getType().isAir()) return; ItemStack cur = p.getInventory().getHelmet(); p.getInventory().setHelmet(h.clone()); p.getInventory().setItemInMainHand(cur != null ? cur : new ItemStack(Material.AIR)); p.sendMessage(msgRaw("&#38D399Nice hat!")); }
    private void handleNick(Player p, String[] args) { if (!requireAdmin(p) || args.length < 1) return; if (args[0].equalsIgnoreCase("off")) p.displayName(Component.text(p.getName())); else p.displayName(ColorUtil.color(args[0])); p.sendMessage(msgRaw("&#38D399Nickname updated.")); }
    private void handlePing(Player p, String[] args) { Player t = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p; if (t == null) return; int ms = t.getPing(); p.sendMessage(msgRaw("&#FFB800" + t.getName() + "&7: " + (ms < 80 ? "&#38D399" : ms < 160 ? "&#FFB800" : "&#FF1E42") + ms + "ms")); }
    private void handleSeen(CommandSender s, String[] args) { if (args.length < 1) return; Player on = Bukkit.getPlayerExact(args[0]); if (on != null) { s.sendMessage(msgRaw("&#FFB800" + on.getName() + " &7is &#38D399ONLINE")); return; } long ts = store.getLastSeen(args[0]); s.sendMessage(ts > 0 ? msgRaw("&#FFB800" + args[0] + " &7last seen: &#FF6B35" + new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(ts))) : msgRaw("&7No record.")); }
    private void handlePtime(Player p, String[] args) { if (args.length < 1) return; switch (args[0].toLowerCase()) { case "day" -> p.setPlayerTime(1000L, false); case "night" -> p.setPlayerTime(18000L, false); case "reset" -> p.resetPlayerTime(); } p.sendMessage(msgRaw("&#38D399Personal time updated.")); }

    private void handleTempBanIp(CommandSender sender, String[] args) {
        if (!requireAdmin(sender) || args.length < 2) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/tempbanip <player|ip> <duration> [reason]")); return; }
        long durMs = PunishmentManager.parseDurationMs(args[1]);
        if (durMs <= 0) { sender.sendMessage(msgRaw("&#FF1E42Invalid duration (e.g. 1h, 7d, 30d).")); return; }
        String reason = args.length >= 3 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "Temp IP banned.";
        Player online = Bukkit.getPlayerExact(args[0]);
        String ip = (online != null && online.getAddress() != null && online.getAddress().getAddress() != null)
                ? online.getAddress().getAddress().getHostAddress() : args[0];
        long exp = System.currentTimeMillis() + durMs;
        punishments.setTempIpBan(ip, reason, sender.getName(), exp);
        if (online != null) online.kick(formatBanScreen(new PunishmentManager.Entry(online.getName(), reason, sender.getName(), exp), "TEMP IP BANNED"));
        sender.sendMessage(msgRaw("&#FF1E42Temp IP-banned &#FFB800" + ip + " &7for &#FFB800" + PunishmentManager.formatRemaining(exp) + "&7."));
        DiscordLogger.send(this, "Temp IP-Ban", "**" + ip + "** temp-banned for " + PunishmentManager.formatRemaining(exp) + " by " + sender.getName() + "\nReason: " + reason, 0xFF1E42);
    }

    private void handleClearWarnings(CommandSender sender, String[] args) {
        if (!requireAdmin(sender) || args.length < 1) { sender.sendMessage(msgRaw("&7Usage: &#FFB800/clearwarnings <player>")); return; }
        int cleared = punishments.clearWarnings(args[0]);
        sender.sendMessage(cleared > 0 ? msgRaw("&#38D399Cleared &#FFB800" + cleared + " &7warning(s) for &#FFB800" + args[0] + "&7.") : msgRaw("&7No warnings found for &#FFB800" + args[0] + "&7."));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        String cmd = command.getName().toLowerCase();
        String prefix = args[args.length - 1].toLowerCase();
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            switch (cmd) {
                case "tpa", "tphere", "tp", "msg", "ignore", "fly", "heal", "feed", "god", "invsee", "clear", "kick", "ban", "tempban", "banip", "mute", "tempmute", "jail", "unjail", "warn", "warnings", "whois", "bal", "pay", "ping", "playtime", "seen" -> { for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(prefix)) out.add(p.getName()); }
                case "home", "delhome" -> { for (String h : store.getHomes(player.getUniqueId())) if (h.startsWith(prefix)) out.add(h); }
                case "warp", "delwarp" -> { for (String w : store.getWarps()) if (w.startsWith(prefix)) out.add(w); }
                case "kit", "delkit" -> { for (String k : kits.getKitNames()) if (k.startsWith(prefix)) out.add(k); }
                case "gm" -> { for (String m : List.of("s", "c", "a", "sp")) if (m.startsWith(prefix)) out.add(m); }
                case "eco" -> { for (String m : List.of("give", "take", "set")) if (m.startsWith(prefix)) out.add(m); }
                case "ptime" -> { for (String t : List.of("day", "night", "reset")) if (t.startsWith(prefix)) out.add(t); }
                case "pweather" -> { for (String w : List.of("sun", "rain", "reset")) if (w.startsWith(prefix)) out.add(w); }
                case "mail" -> { for (String m : List.of("read", "send", "clear")) if (m.startsWith(prefix)) out.add(m); }
                case "ah" -> { if ("sell".startsWith(prefix)) out.add("sell"); }
                case "reports" -> { if ("clear".startsWith(prefix)) out.add("clear"); }
                case "freeze", "ecsee", "report", "trade", "give", "skull", "ext", "burn", "sudo", "clearwarnings", "tempbanip" -> { for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(prefix)) out.add(p.getName()); }
            }
        } else if (args.length == 2) {
            if (cmd.equals("tp") || cmd.equals("gm") || cmd.equals("eco")) { for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(prefix)) out.add(p.getName()); }
            else if (cmd.equals("tempban") || cmd.equals("tempbanip") || cmd.equals("tempmute") || cmd.equals("jail")) { for (String d : List.of("15m", "1h", "6h", "1d", "7d", "30d")) if (d.startsWith(prefix)) out.add(d); }
        }
        return out;
    }
}
