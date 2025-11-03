package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.ClanValidator;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class CreateCommand implements SubCommand {

    private final OneWayClan plugin;

    public CreateCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();
        UUID playerUuid = player.getUniqueId();

        // Player must NOT be in a clan
        if (plugin.getPlayerIndex().isInClan(playerUuid)) {
            msg.send(player, "clan.already-in-clan");
            return;
        }

        if (args.length < 1) {
            msg.send(player, "clan.create.usage");
            return;
        }

        String tag = args[0].toUpperCase();
        ConfigManager config = plugin.getConfigManager();

        // Validate tag format
        if (!ClanValidator.isValidTag(tag, config.getTagMinLength(), config.getTagMaxLength())) {
            msg.send(player, "clan.create.invalid-tag",
                    "{min}", String.valueOf(config.getTagMinLength()),
                    "{max}", String.valueOf(config.getTagMaxLength()));
            return;
        }

        // Check blocked patterns
        if (ClanValidator.isBlocked(tag, config.getBlockedPatterns())) {
            msg.send(player, "clan.create.blocked-tag");
            return;
        }

        // Check tag not taken
        if (plugin.getClanCache().existsByTag(tag)) {
            msg.send(player, "clan.create.tag-taken", "{tag}", tag);
            return;
        }

        // Create the clan
        UUID clanId = UUID.randomUUID();
        long now = System.currentTimeMillis();

        Clan clan = new Clan(clanId, tag, now);
        ClanMember leader = new ClanMember(playerUuid, ClanRole.LIDER, now);
        clan.addMember(playerUuid, leader);
        clan.markDirty();

        // Register in caches
        plugin.getClanCache().put(clan);
        plugin.getPlayerIndex().set(playerUuid, clanId);

        // Save async
        SchedulerUtil.runAsync(plugin, () -> plugin.getClanRepository().saveClan(clan));

        msg.send(player, "clan.create.success", "{tag}", tag);
    }

    @Override
    public String getName() {
        return "criar";
    }

    @Override
    public String getUsage() {
        return "/cla criar <tag>";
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
        return Collections.emptyList();
    }
}
