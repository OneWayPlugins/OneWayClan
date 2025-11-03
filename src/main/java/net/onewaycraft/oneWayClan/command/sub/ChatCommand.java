package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.integration.ChatControlHook;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ChatCommand implements SubCommand {

    private final OneWayClan plugin;

    /**
     * Tracks which players currently have clan chat mode toggled on.
     * Shared across the plugin lifetime.
     */
    private static final Set<UUID> CLAN_CHAT_TOGGLED = ConcurrentHashMap.newKeySet();

    public ChatCommand(OneWayClan plugin) {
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
            // Toggle clan chat mode
            toggleClanChat(player, msg);
            return;
        }

        String subAction = args[0].toLowerCase();

        switch (subAction) {
            case "add" -> handleAddChatAlly(player, args, clan, msg);
            case "remover" -> handleRemoveChatAlly(player, args, clan, msg);
            default -> toggleClanChat(player, msg);
        }
    }

    private void toggleClanChat(Player player, MessageManager msg) {
        UUID playerUuid = player.getUniqueId();
        if (CLAN_CHAT_TOGGLED.contains(playerUuid)) {
            CLAN_CHAT_TOGGLED.remove(playerUuid);
            ChatControlHook.clearWriteChannelSnapshot(playerUuid);
            msg.send(player, "clan.chat.disabled");
        } else {
            CLAN_CHAT_TOGGLED.add(playerUuid);
            ChatControlHook.snapshotWriteChannel(player);
            msg.send(player, "clan.chat.enabled");
        }
    }

    private void handleAddChatAlly(Player player, String[] args, Clan clan, MessageManager msg) {
        UUID playerUuid = player.getUniqueId();

        // Check permission
        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isEmpty() || !PermissionUtil.canManageChatAllies(memberOpt.get().getRole())) {
            msg.send(player, "command.no-permission");
            return;
        }

        if (args.length < 2) {
            msg.send(player, "clan.chat.add-usage");
            return;
        }

        String allyTag = args[1].toUpperCase();
        Optional<Clan> allyClanOpt = plugin.getClanCache().getByTag(allyTag);

        if (allyClanOpt.isEmpty()) {
            msg.send(player, "clan.chat.ally-not-found", "{tag}", allyTag);
            return;
        }

        Clan allyClan = allyClanOpt.get();

        // Must be allies first
        if (!clan.getAllies().contains(allyClan.getId())) {
            msg.send(player, "clan.chat.not-allies", "{tag}", allyTag);
            return;
        }

        if (clan.getChatAllies().contains(allyClan.getId())) {
            msg.send(player, "clan.chat.already-chat-ally", "{tag}", allyTag);
            return;
        }

        clan.getChatAllies().add(allyClan.getId());
        clan.markDirty();

        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.chat.ally-added", "{tag}", allyTag);
    }

    private void handleRemoveChatAlly(Player player, String[] args, Clan clan, MessageManager msg) {
        UUID playerUuid = player.getUniqueId();

        Optional<ClanMember> memberOpt = clan.getMemberByUuid(playerUuid);
        if (memberOpt.isEmpty() || !PermissionUtil.canManageChatAllies(memberOpt.get().getRole())) {
            msg.send(player, "command.no-permission");
            return;
        }

        if (args.length < 2) {
            msg.send(player, "clan.chat.remove-usage");
            return;
        }

        String allyTag = args[1].toUpperCase();
        Optional<Clan> allyClanOpt = plugin.getClanCache().getByTag(allyTag);

        if (allyClanOpt.isEmpty()) {
            msg.send(player, "clan.chat.ally-not-found", "{tag}", allyTag);
            return;
        }

        Clan allyClan = allyClanOpt.get();

        if (!clan.getChatAllies().contains(allyClan.getId())) {
            msg.send(player, "clan.chat.not-chat-ally", "{tag}", allyTag);
            return;
        }

        clan.getChatAllies().remove(allyClan.getId());
        clan.markDirty();

        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.chat.ally-removed", "{tag}", allyTag);
    }

    /**
     * Returns whether the given player currently has clan chat mode toggled on.
     */
    public static boolean isClanChatActive(UUID playerUuid) {
        return CLAN_CHAT_TOGGLED.contains(playerUuid);
    }

    /**
     * Removes a player from the toggled set (e.g. on quit or clan leave).
     */
    public static void removeToggle(UUID playerUuid) {
        CLAN_CHAT_TOGGLED.remove(playerUuid);
    }

    @Override
    public String getName() {
        return "chat";
    }

    @Override
    public String getUsage() {
        return "/cla chat [add|remover <tag>]";
    }

    @Override
    public ClanRole getMinimumRole() {
        return null; // RECRUTA can toggle, but SUBLIDER needed for add/remover -- checked internally
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return List.of("add", "remover").stream()
                    .filter(s -> s.startsWith(partial))
                    .toList();
        }

        if (args.length == 2 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remover"))) {
            UUID playerUuid = player.getUniqueId();
            Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
            if (clanIdOpt.isEmpty()) return Collections.emptyList();

            Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
            if (clanOpt.isEmpty()) return Collections.emptyList();

            Clan clan = clanOpt.get();
            String partial = args[1].toLowerCase();

            if (args[0].equalsIgnoreCase("add")) {
                // Suggest ally tags not yet in chatAllies
                List<String> suggestions = new ArrayList<>();
                for (UUID allyId : clan.getAllies()) {
                    if (!clan.getChatAllies().contains(allyId)) {
                        plugin.getClanCache().get(allyId)
                                .map(Clan::getTag)
                                .filter(tag -> tag.toLowerCase().startsWith(partial))
                                .ifPresent(suggestions::add);
                    }
                }
                return suggestions;
            } else {
                // Suggest current chat ally tags
                List<String> suggestions = new ArrayList<>();
                for (UUID chatAllyId : clan.getChatAllies()) {
                    plugin.getClanCache().get(chatAllyId)
                            .map(Clan::getTag)
                            .filter(tag -> tag.toLowerCase().startsWith(partial))
                            .ifPresent(suggestions::add);
                }
                return suggestions;
            }
        }

        return Collections.emptyList();
    }
}
