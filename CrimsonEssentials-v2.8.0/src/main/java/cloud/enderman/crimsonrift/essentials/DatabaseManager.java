package cloud.enderman.crimsonrift.essentials;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.logging.Level;

public class DatabaseManager {

    private final JavaPlugin plugin;
    private Connection connection;
    private String type = "yaml";

    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
        init();
    }

    public boolean isSqlActive() {
        return !type.equals("yaml") && connection != null;
    }

    public String getType() {
        return type;
    }

    public void init() {
        close();
        this.type = plugin.getConfig().getString("storage.type", "yaml").trim().toLowerCase();
        if (type.equals("yaml")) {
            plugin.getLogger().info("Storage backend: YAML (lightweight mode)");
            return;
        }
        try {
            if (type.equals("sqlite")) {
                File dbFile = new File(plugin.getDataFolder(), plugin.getConfig().getString("storage.sqlite-file", "crimsonessentials.db"));
                plugin.getDataFolder().mkdirs();
                connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
            } else if (type.equals("mysql") || type.equals("mariadb")) {
                String host = plugin.getConfig().getString("storage.mysql.host", "localhost");
                int port = plugin.getConfig().getInt("storage.mysql.port", 3306);
                String db = plugin.getConfig().getString("storage.mysql.database", "crimsonessentials");
                String user = plugin.getConfig().getString("storage.mysql.username", "root");
                String pass = plugin.getConfig().getString("storage.mysql.password", "");
                String url = "jdbc:mysql://" + host + ":" + port + "/" + db + "?useSSL=false&autoReconnect=true";
                connection = DriverManager.getConnection(url, user, pass);
            } else {
                plugin.getLogger().warning("Unknown storage.type '" + type + "', falling back to yaml.");
                this.type = "yaml";
                return;
            }
            createTables();
            plugin.getLogger().info("Storage backend connected: " + type.toUpperCase());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Could not connect to " + type + " database — falling back to YAML.", e);
            this.type = "yaml";
            connection = null;
        }
    }

    private void createTables() throws Exception {
        try (Statement st = connection.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ce_economy (player VARCHAR(32) PRIMARY KEY, balance DOUBLE NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ce_seen (player VARCHAR(32) PRIMARY KEY, last_seen BIGINT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ce_mail (id INTEGER PRIMARY KEY, recipient VARCHAR(32) NOT NULL, body TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ce_kv (k VARCHAR(128) PRIMARY KEY, v TEXT NOT NULL)");
        }
    }

    public void syncBalanceAsync(String playerName, double balance) {
        if (!isSqlActive()) return;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            String sql = type.equals("sqlite")
                    ? "INSERT INTO ce_economy(player, balance) VALUES(?, ?) ON CONFLICT(player) DO UPDATE SET balance = excluded.balance"
                    : "REPLACE INTO ce_economy(player, balance) VALUES(?, ?)";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerName.toLowerCase());
                ps.setDouble(2, balance);
                ps.executeUpdate();
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "SQL balance sync failed for " + playerName, e);
            }
        });
    }

    public void syncSeenAsync(String playerName, long epochMs) {
        if (!isSqlActive()) return;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            String sql = type.equals("sqlite")
                    ? "INSERT INTO ce_seen(player, last_seen) VALUES(?, ?) ON CONFLICT(player) DO UPDATE SET last_seen = excluded.last_seen"
                    : "REPLACE INTO ce_seen(player, last_seen) VALUES(?, ?)";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerName.toLowerCase());
                ps.setLong(2, epochMs);
                ps.executeUpdate();
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "SQL seen sync failed for " + playerName, e);
            }
        });
    }

    public void close() {
        if (connection != null) {
            try { connection.close(); } catch (Exception ignored) {}
            connection = null;
        }
    }
}
