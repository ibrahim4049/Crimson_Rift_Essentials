package cloud.enderman.crimsonrift.essentials;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class ExtraFeatures implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final CrimsonEssentials plugin;
    private final Map<UUID, Long> combatUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> warmupTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Location> warmupStarts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActivityMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> rtpCooldownUntil = new ConcurrentHashMap<>();
    private BukkitTask afkTask;

    public ExtraFeatures(CrimsonEssentials plugin) {
        this.plugin = plugin;
        startAfkTask();
    }

    public void shutdown() {
        if (afkTask != null) afkTask.cancel();
        for (BukkitTask t : warmupTasks.values()) t.cancel();
        warmupTasks.clear();
        warmupStarts.clear();
        combatUntilMs.clear();
        lastActivityMs.clear();
        rtpCooldownUntil.clear();
    }

    private void startAfkTask() {
        afkTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int mins = plugin.getConfig().getInt("settings.afk-timeout-minutes", 5);
            if (mins <= 0) return;
            long thresholdMs = mins * 60_000L;
            long now = System.currentTimeMillis();
            for (Player p : Bukkit.getOnlinePlayers()) {
                long last = lastActivityMs.getOrDefault(p.getUniqueId(), now);
                if (now - last >= thresholdMs && !plugin.isAfk(p.getUniqueId())) {
                    plugin.setAfk(p, true);
                }
            }
        }, 20L * 30, 20L * 30);
    }

    public void touchActivity(Player p) {
        lastActivityMs.put(p.getUniqueId(), System.currentTimeMillis());
        if (plugin.isAfk(p.getUniqueId())) {
            plugin.setAfk(p, false);
        }
    }

    public int getMaxHomes(Player player) {
        if (player.hasPermission("crimsonessentials.admin")) return 99;
        int best = plugin.getConfig().getInt("settings.max-homes", 3);
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase();
            if (perm.startsWith("crimsonessentials.homes.")) {
                try {
                    int n = Integer.parseInt(perm.substring("crimsonessentials.homes.".length()));
                    if (n > best) best = n;
                } catch (NumberFormatException ignored) {}
            }
        }
        return best;
    }

    public boolean isCombatTagged(Player player) {
        if (player.hasPermission("crimsonessentials.admin")) return false;
        long until = combatUntilMs.getOrDefault(player.getUniqueId(), 0L);
        return System.currentTimeMillis() < until;
    }

    public long getCombatRemainingSeconds(Player player) {
        long until = combatUntilMs.getOrDefault(player.getUniqueId(), 0L);
        long rem = until - System.currentTimeMillis();
        return rem > 0 ? (long) Math.ceil(rem / 1000.0) : 0L;
    }

    public void teleportWithWarmup(Player player, Location dest, Component successMsg) {
        if (isCombatTagged(player)) {
            player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42Cannot teleport while in combat! &8(&#FFB800" + getCombatRemainingSeconds(player) + "s&8)"));
            return;
        }
        int warmupSec = player.hasPermission("crimsonessentials.admin")
                ? 0
                : Math.max(0, plugin.getConfig().getInt("settings.teleport-warmup-seconds", 3));
        if (warmupSec <= 0) {
            player.teleport(dest);
            player.sendMessage(successMsg);
            return;
        }
        cancelWarmup(player.getUniqueId());
        warmupStarts.put(player.getUniqueId(), player.getLocation().clone());
        player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &7Teleporting in &#FFB800" + warmupSec + "s&7... don't move!"));
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            warmupTasks.remove(player.getUniqueId());
            warmupStarts.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            if (isCombatTagged(player)) {
                player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42Teleport cancelled — you entered combat!"));
                return;
            }
            player.teleport(dest);
            player.sendMessage(successMsg);
        }, warmupSec * 20L);
        warmupTasks.put(player.getUniqueId(), task);
    }

    private void cancelWarmup(UUID uuid) {
        BukkitTask t = warmupTasks.remove(uuid);
        if (t != null) t.cancel();
        warmupStarts.remove(uuid);
    }

    public void runRandomTeleport(Player player) {
        if (isCombatTagged(player)) {
            player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42Cannot use /rtp in combat!"));
            return;
        }
        int cdSec = Math.max(0, plugin.getConfig().getInt("settings.rtp-cooldown-seconds", 60));
        long until = rtpCooldownUntil.getOrDefault(player.getUniqueId(), 0L);
        if (!player.hasPermission("crimsonessentials.admin") && System.currentTimeMillis() < until) {
            long rem = (long) Math.ceil((until - System.currentTimeMillis()) / 1000.0);
            player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF6B35/rtp recharging: &#FFB800" + rem + "s"));
            return;
        }
        String wName = plugin.getConfig().getString("settings.rtp-world", "survival");
        World world = Bukkit.getWorld(wName);
        if (world == null) world = player.getWorld();
        int radius = Math.max(100, plugin.getConfig().getInt("settings.rtp-max-radius", 2500));

        Location found = null;
        for (int i = 0; i < 12; i++) {
            int x = ThreadLocalRandom.current().nextInt(-radius, radius);
            int z = ThreadLocalRandom.current().nextInt(-radius, radius);
            Block highest = world.getHighestBlockAt(x, z);
            Material mat = highest.getType();
            if (mat.isSolid() && mat != Material.LAVA && mat != Material.WATER && mat != Material.CACTUS && mat != Material.MAGMA_BLOCK) {
                found = highest.getLocation().add(0.5, 1.0, 0.5);
                break;
            }
        }
        if (found == null) {
            player.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42Could not find a safe spot, try again!"));
            return;
        }
        rtpCooldownUntil.put(player.getUniqueId(), System.currentTimeMillis() + cdSec * 1000L);
        teleportWithWarmup(player, found, ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#38D399Randomly teleported to &#FFB800" + found.getBlockX() + ", " + found.getBlockY() + ", " + found.getBlockZ()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        int tagSec = plugin.getConfig().getInt("settings.combat-tag-seconds", 10);
        if (tagSec <= 0) return;
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            long expire = System.currentTimeMillis() + (tagSec * 1000L);
            combatUntilMs.put(victim.getUniqueId(), expire);
            combatUntilMs.put(attacker.getUniqueId(), expire);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;
        if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY() || from.getBlockZ() != to.getBlockZ()) {
            touchActivity(p);
            if (warmupTasks.containsKey(p.getUniqueId())) {
                cancelWarmup(p.getUniqueId());
                p.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42Teleport cancelled because you moved!"));
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID u = event.getPlayer().getUniqueId();
        cancelWarmup(u);
        combatUntilMs.remove(u);
        lastActivityMs.remove(u);
    }

    // --- Interactive Signs: [Warp], [Kit], [Heal], [Trash], [Lobby] ---

    @EventHandler(ignoreCancelled = true)
    public void onSignCreate(SignChangeEvent event) {
        Player p = event.getPlayer();
        String line0 = event.line(0) != null ? PLAIN.serialize(event.line(0)).trim() : "";
        String lower = line0.toLowerCase();
        if (!Set.of("[warp]", "[kit]", "[heal]", "[trash]", "[lobby]").contains(lower)) return;
        if (!p.hasPermission("crimsonessentials.admin")) {
            event.setCancelled(true);
            p.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#FF1E42No permission to create special signs."));
            return;
        }
        String label = switch (lower) {
            case "[warp]" -> "&#FF1E42&l[Warp]";
            case "[kit]" -> "&#FFB800&l[Kit]";
            case "[heal]" -> "&#38D399&l[Heal]";
            case "[trash]" -> "&#FF6B35&l[Trash]";
            case "[lobby]" -> "&#FF1E42&l[Lobby]";
            default -> line0;
        };
        event.line(0, ColorUtil.color(label));
        p.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#38D399Created interactive sign!"));
    }

    @EventHandler
    public void onSignClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = event.getClickedBlock();
        if (b == null || !(b.getState() instanceof Sign sign)) return;
        var side = sign.getSide(Side.FRONT);
        String header = PLAIN.serialize(side.line(0)).trim().toLowerCase();
        String arg = PLAIN.serialize(side.line(1)).trim();
        Player p = event.getPlayer();
        switch (header) {
            case "[warp]" -> { if (!arg.isEmpty()) p.performCommand("warp " + arg); }
            case "[kit]" -> { if (!arg.isEmpty()) p.performCommand("kit " + arg); }
            case "[heal]" -> {
                var maxAttr = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                p.setHealth(maxAttr != null ? maxAttr.getValue() : 20.0);
                p.setFoodLevel(20);
                p.setSaturation(20f);
                p.sendMessage(ColorUtil.color("&#FF1E42&l✦ ᴄʀɪᴍꜱᴏɴ &8» &#38D399Healed!"));
            }
            case "[trash]" -> p.performCommand("trash");
            case "[lobby]" -> p.performCommand("lobby");
        }
    }
}
