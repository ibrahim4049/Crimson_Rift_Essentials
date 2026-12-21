package cloud.enderman.crimsonrift.essentials;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PapiExpansion extends PlaceholderExpansion {

    private final CrimsonEssentials plugin;
    private final EconomyManager economy;
    private final DataStore store;
    private final PunishmentManager punishments;
    private final ExtraFeatures extras;

    public PapiExpansion(CrimsonEssentials plugin, EconomyManager economy, DataStore store, PunishmentManager punishments, ExtraFeatures extras) {
        this.plugin = plugin;
        this.economy = economy;
        this.store = store;
        this.punishments = punishments;
        this.extras = extras;
    }

    @Override public @NotNull String getIdentifier() { return "crimsonessentials"; }
    @Override public @NotNull String getAuthor() { return "Crimson Rift"; }
    @Override public @NotNull String getVersion() { return "2.7.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null || offlinePlayer.getName() == null) return "";
        String name = offlinePlayer.getName();
        Player online = offlinePlayer.getPlayer();

        return switch (params.toLowerCase()) {
            case "balance", "bal" -> String.format("%.2f", economy.getBalance(name));
            case "balance_formatted", "bal_formatted" -> economy.format(economy.getBalance(name));
            case "warnings" -> String.valueOf(punishments.getWarnings(name).size());
            case "homes" -> String.valueOf(store.getHomes(offlinePlayer.getUniqueId()).size());
            case "max_homes" -> online != null ? String.valueOf(extras.getMaxHomes(online)) : String.valueOf(plugin.getConfig().getInt("settings.max-homes", 3));
            case "afk" -> plugin.isAfk(offlinePlayer.getUniqueId()) ? "AFK" : "";
            case "ping" -> online != null ? String.valueOf(online.getPing()) : "0";
            case "playtime" -> {
                if (online == null) yield "0m";
                long ticks = online.getStatistic(Statistic.PLAY_ONE_MINUTE);
                long mins = ticks / 1200L;
                long hrs = mins / 60L;
                mins %= 60L;
                yield hrs > 0 ? hrs + "h " + mins + "m" : mins + "m";
            }
            default -> null;
        };
    }
}
