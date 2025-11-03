package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.model.ClanStats;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

public class InfoCommand implements SubCommand {

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd/MM/yyyy");

    private final OneWayClan plugin;

    public InfoCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        Clan clan;

        if (args.length > 0) {
            // Lookup by tag
            String tag = args[0].toUpperCase();
            Optional<Clan> clanOpt = plugin.getClanCache().getByTag(tag);
            if (clanOpt.isEmpty()) {
                msg.send(player, "clan.info.not-found", "{tag}", tag);
                return;
            }
            clan = clanOpt.get();
        } else {
            // Show own clan
            UUID playerUuid = player.getUniqueId();
            Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
            if (clanIdOpt.isEmpty()) {
                msg.send(player, "clan.info.usage");
                return;
            }
            Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
            if (clanOpt.isEmpty()) return;
            clan = clanOpt.get();
        }

        ClanStats stats = clan.getStats();
        String leaderName = clan.getLeader()
                .map(m -> Bukkit.getOfflinePlayer(m.getUuid()).getName())
                .orElse("???");

        String createdDate = DATE_FORMAT.format(new Date(clan.getCreatedAt()));

        // Build member list by role
        String members = clan.getMembers().values().stream()
                .sorted((a, b) -> Integer.compare(b.getRole().getLevel(), a.getRole().getLevel()))
                .map(m -> {
                    String name = Bukkit.getOfflinePlayer(m.getUuid()).getName();
                    return m.getRole().getDisplayName() + " " + (name != null ? name : "???");
                })
                .collect(Collectors.joining(", "));

        // Build ally list
        String allies = clan.getAllies().stream()
                .map(id -> plugin.getClanCache().get(id).map(Clan::getTag).orElse("???"))
                .collect(Collectors.joining(", "));
        if (allies.isEmpty()) allies = "-";

        msg.send(player, "clan.info.header", "{tag}", clan.getTag());
        msg.send(player, "clan.info.leader", "{leader}", leaderName);
        msg.send(player, "clan.info.created", "{date}", createdDate);
        msg.send(player, "clan.info.members",
                "{count}", String.valueOf(clan.getMemberCount()),
                "{list}", members);
        msg.send(player, "clan.info.stats",
                "{kills}", String.valueOf(stats.getKills()),
                "{deaths}", String.valueOf(stats.getDeaths()),
                "{kdr}", String.format("%.2f", stats.getKdr()));
        msg.send(player, "clan.info.allies", "{allies}", allies);
        msg.send(player, "clan.info.pvp",
                "{status}", clan.isPvpEnabled() ? "Ativado" : "Desativado");
    }

    @Override
    public String getName() {
        return "info";
    }

    @Override
    public String getUsage() {
        return "/cla info [tag]";
    }

    @Override
    public ClanRole getMinimumRole() {
        return null;
    }

    @Override
    public boolean requiresClan() {
        return false;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return plugin.getClanCache().getAllTags().stream()
                    .filter(tag -> tag.toLowerCase().startsWith(partial))
                    .toList();
        }
        return Collections.emptyList();
    }
}
