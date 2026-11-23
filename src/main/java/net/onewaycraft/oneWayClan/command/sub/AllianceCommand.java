package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AllianceCommand implements SubCommand {

    private final OneWayClan plugin;

    /**
     * Pending alliance requests: key = target clan ID, value = requesting clan ID.
     */
    private static final ConcurrentHashMap<UUID, UUID> PENDING_REQUESTS = new ConcurrentHashMap<>();

    public AllianceCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
        if (clanIdOpt.isEmpty()) return;

        Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
        if (clanOpt.isEmpty()) return;

        Clan clan = clanOpt.get();

        if (args.length == 0) {
            msg.send(player, "clan.alliance.usage");
            return;
        }

        String action = args[0].toLowerCase();

        switch (action) {
            case "aceitar" -> handleAccept(player, clan, msg);
            case "recusar" -> handleDeny(player, clan, msg);
            case "romper" -> {
                if (args.length < 2) {
                    msg.send(player, "clan.alliance.break-usage");
                    return;
                }
                handleBreak(player, clan, args[1].toUpperCase(), msg);
            }
            default -> {
                // Treat as a clan tag to request alliance with
                handleRequest(player, clan, args[0].toUpperCase(), msg);
            }
        }
    }

    private void handleRequest(Player player, Clan clan, String targetTag, MessageManager msg) {
        Optional<Clan> targetOpt = plugin.getClanCache().getByTag(targetTag);
        if (targetOpt.isEmpty()) {
            msg.send(player, "clan.alliance.clan-not-found", "{tag}", targetTag);
            return;
        }

        Clan targetClan = targetOpt.get();

        if (targetClan.getId().equals(clan.getId())) {
            msg.send(player, "clan.alliance.cannot-ally-self");
            return;
        }

        if (clan.getAllies().contains(targetClan.getId())) {
            msg.send(player, "clan.alliance.already-allies", "{tag}", targetTag);
            return;
        }

        if (PENDING_REQUESTS.containsKey(targetClan.getId())
                && PENDING_REQUESTS.get(targetClan.getId()).equals(clan.getId())) {
            msg.send(player, "clan.alliance.already-requested", "{tag}", targetTag);
            return;
        }

        PENDING_REQUESTS.put(targetClan.getId(), clan.getId());

        msg.send(player, "clan.alliance.request-sent", "{tag}", targetTag);

        // Notify the target clan's online members
        Set<UUID> targetMembers = targetClan.getMembers().keySet();
        msg.broadcast(targetMembers, "clan.alliance.request-received", "{tag}", clan.getTag());
    }

    private void handleAccept(Player player, Clan clan, MessageManager msg) {
        UUID requestingClanId = PENDING_REQUESTS.get(clan.getId());
        if (requestingClanId == null) {
            msg.send(player, "clan.alliance.no-pending");
            return;
        }

        Optional<Clan> requestingClanOpt = plugin.getClanCache().get(requestingClanId);
        if (requestingClanOpt.isEmpty()) {
            PENDING_REQUESTS.remove(clan.getId());
            msg.send(player, "clan.alliance.clan-no-longer-exists");
            return;
        }

        Clan requestingClan = requestingClanOpt.get();

        // Form alliance both ways
        clan.getAllies().add(requestingClan.getId());
        requestingClan.getAllies().add(clan.getId());
        clan.markDirty();
        requestingClan.markDirty();

        PENDING_REQUESTS.remove(clan.getId());

        plugin.getClanRepository().saveAsync(clan);
        plugin.getClanRepository().saveAsync(requestingClan);

        msg.broadcast(clan.getMembers().keySet(), "clan.alliance.formed",
                "{tag}", requestingClan.getTag());
        msg.broadcast(requestingClan.getMembers().keySet(), "clan.alliance.formed",
                "{tag}", clan.getTag());
    }

    private void handleDeny(Player player, Clan clan, MessageManager msg) {
        UUID requestingClanId = PENDING_REQUESTS.get(clan.getId());
        if (requestingClanId == null) {
            msg.send(player, "clan.alliance.no-pending");
            return;
        }

        Optional<Clan> requestingClanOpt = plugin.getClanCache().get(requestingClanId);
        PENDING_REQUESTS.remove(clan.getId());

        msg.send(player, "clan.alliance.denied");

        requestingClanOpt.ifPresent(requestingClan ->
                msg.broadcast(requestingClan.getMembers().keySet(), "clan.alliance.denied-notification",
                        "{tag}", clan.getTag()));
    }

    private void handleBreak(Player player, Clan clan, String targetTag, MessageManager msg) {
        Optional<Clan> targetOpt = plugin.getClanCache().getByTag(targetTag);
        if (targetOpt.isEmpty()) {
            msg.send(player, "clan.alliance.clan-not-found", "{tag}", targetTag);
            return;
        }

        Clan targetClan = targetOpt.get();

        if (!clan.getAllies().contains(targetClan.getId())) {
            msg.send(player, "clan.alliance.not-allies", "{tag}", targetTag);
            return;
        }

        // Break alliance both ways
        clan.getAllies().remove(targetClan.getId());
        targetClan.getAllies().remove(clan.getId());

        // Also remove from chat allies
        clan.getChatAllies().remove(targetClan.getId());
        targetClan.getChatAllies().remove(clan.getId());

        clan.markDirty();
        targetClan.markDirty();

        plugin.getClanRepository().saveAsync(clan);
        plugin.getClanRepository().saveAsync(targetClan);

        msg.broadcast(clan.getMembers().keySet(), "clan.alliance.broken",
                "{tag}", targetClan.getTag());
        msg.broadcast(targetClan.getMembers().keySet(), "clan.alliance.broken",
                "{tag}", clan.getTag());
    }

    /**
     * Removes all pending requests involving a specific clan (e.g. on disband).
     */
    public static void clearPendingRequests(UUID clanId) {
        PENDING_REQUESTS.entrySet().removeIf(
                entry -> entry.getKey().equals(clanId) || entry.getValue().equals(clanId));
    }

    @Override
    public String getName() {
        return "alianca";
    }

    @Override
    public String getUsage() {
        return "/cla alianca <tag|aceitar|recusar|romper <tag>>";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.SUBLIDER;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.MANAGE_ALLIANCE;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            List<String> suggestions = new ArrayList<>(List.of("aceitar", "recusar", "romper"));
            // Add all clan tags as possible alliance targets
            suggestions.addAll(plugin.getClanCache().getAllTags());

            return suggestions.stream()
                    .filter(s -> s.toLowerCase().startsWith(partial))
                    .toList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("romper")) {
            UUID playerUuid = player.getUniqueId();
            Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
            if (clanIdOpt.isEmpty()) return Collections.emptyList();

            Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
            if (clanOpt.isEmpty()) return Collections.emptyList();

            Clan clan = clanOpt.get();
            String partial = args[1].toLowerCase();

            List<String> allyTags = new ArrayList<>();
            for (UUID allyId : clan.getAllies()) {
                plugin.getClanCache().get(allyId)
                        .map(Clan::getTag)
                        .filter(tag -> tag.toLowerCase().startsWith(partial))
                        .ifPresent(allyTags::add);
            }
            return allyTags;
        }

        return Collections.emptyList();
    }
}
