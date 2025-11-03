package net.onewaycraft.oneWayClan.integration;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

public class ClanExpansion extends PlaceholderExpansion {

    private final OneWayClan plugin;

    public ClanExpansion(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "onewayclan";
    }

    @Override
    public @NotNull String getAuthor() {
        return "OneWayCraft";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public boolean canRegister() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }

        PlayerIndex playerIndex = plugin.getPlayerIndex();
        ClanCache clanCache = plugin.getClanCache();

        Optional<UUID> optClanId = playerIndex.getClanId(player.getUniqueId());

        switch (params) {
            case "has_clan":
                return optClanId.isPresent() ? "true" : "false";

            case "tag": {
                return optClanId.flatMap(clanCache::get)
                        .map(Clan::getTag)
                        .orElse("");
            }

            case "role": {
                return optClanId.flatMap(clanCache::get)
                        .flatMap(clan -> clan.getMemberByUuid(player.getUniqueId()))
                        .map(member -> member.getRole().getDisplayName())
                        .orElse("");
            }

            case "role_level": {
                return optClanId.flatMap(clanCache::get)
                        .flatMap(clan -> clan.getMemberByUuid(player.getUniqueId()))
                        .map(member -> String.valueOf(member.getRole().getLevel()))
                        .orElse("0");
            }

            case "members": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.valueOf(clan.getMemberCount()))
                        .orElse("0");
            }

            case "kills": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.valueOf(clan.getStats().getKills()))
                        .orElse("0");
            }

            case "deaths": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.valueOf(clan.getStats().getDeaths()))
                        .orElse("0");
            }

            case "kdr": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.format("%.2f", clan.getStats().getKdr()))
                        .orElse("0.00");
            }

            case "bases_raided": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.valueOf(clan.getStats().getBasesRaided()))
                        .orElse("0");
            }

            case "allies": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> clan.getAllies().stream()
                                .map(allyId -> clanCache.get(allyId)
                                        .map(Clan::getTag)
                                        .orElse(""))
                                .filter(tag -> !tag.isEmpty())
                                .collect(Collectors.joining(",")))
                        .orElse("");
            }

            case "allies_count": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> String.valueOf(clan.getAllies().size()))
                        .orElse("0");
            }

            case "pvp": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> clan.isPvpEnabled() ? "ativado" : "desativado")
                        .orElse("");
            }

            case "has_base": {
                return optClanId.flatMap(clanCache::get)
                        .map(clan -> clan.getBase() != null ? "true" : "false")
                        .orElse("false");
            }

            default:
                return null;
        }
    }
}
