package cloud.enderman.crimsonrift.essentials;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.util.Collection;

public class ProxyBridge implements PluginMessageListener {

    private static final String CHANNEL = "BungeeCord";
    private final CrimsonEssentials plugin;
    private boolean registered = false;

    public ProxyBridge(CrimsonEssentials plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        boolean enabled = plugin.getConfig().getBoolean("proxy.enabled", false);
        if (enabled && !registered) {
            plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
            plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);
            registered = true;
            plugin.getLogger().info("Proxy bridge enabled (BungeeCord / Velocity channel).");
        } else if (!enabled && registered) {
            shutdown();
        }
    }

    public void shutdown() {
        if (!registered) return;
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin, CHANNEL, this);
        registered = false;
    }

    public boolean isEnabled() { return registered; }

    public void sendPlayerToServer(Player p, String serverName) {
        if (!registered) {
            p.sendMessage(ColorUtil.color("&#FF1E42Proxy mode is disabled in config.yml (proxy.enabled: false)."));
            return;
        }
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF("Connect");
            out.writeUTF(serverName);
            p.sendPluginMessage(plugin, CHANNEL, b.toByteArray());
            p.sendMessage(ColorUtil.color("&#38D399Connecting you to &#FFB800" + serverName + "&7..."));
        } catch (IOException e) {
            p.sendMessage(ColorUtil.color("&#FF1E42Failed to connect to " + serverName));
        }
    }

    public void broadcastCrossServer(String subType, String message) {
        if (!registered) return;
        Collection<? extends Player> online = Bukkit.getOnlinePlayers();
        if (online.isEmpty()) return;
        Player carrier = online.iterator().next();
        try {
            ByteArrayOutputStream msgBytes = new ByteArrayOutputStream();
            DataOutputStream msgOut = new DataOutputStream(msgBytes);
            msgOut.writeUTF(subType);
            msgOut.writeUTF(message);

            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF("Forward");
            out.writeUTF("ONLINE");
            out.writeUTF("CrimsonEssentials");
            byte[] payload = msgBytes.toByteArray();
            out.writeShort(payload.length);
            out.write(payload);

            carrier.sendPluginMessage(plugin, CHANNEL, b.toByteArray());
        } catch (IOException ignored) {}
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, byte @NotNull [] message) {
        if (!channel.equals(CHANNEL)) return;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
            String sub = in.readUTF();
            if (!sub.equals("CrimsonEssentials")) return;
            short len = in.readShort();
            byte[] data = new byte[len];
            in.readFully(data);
            DataInputStream inner = new DataInputStream(new ByteArrayInputStream(data));
            String type = inner.readUTF();
            String body = inner.readUTF();
            if (type.equals("bc")) {
                Bukkit.getServer().sendMessage(ColorUtil.color("&#FF1E42&l✦ ɴᴇᴛᴡᴏʀᴋ &8» &f" + body));
            } else if (type.equals("sc")) {
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.hasPermission("crimsonessentials.admin")) {
                        o.sendMessage(ColorUtil.color("&#FF1E42[&#FFB800ɴᴇᴛ-ꜱᴛᴀꜰꜰ&#FF1E42] &f" + body));
                    }
                }
            }
        } catch (IOException ignored) {}
    }
}
