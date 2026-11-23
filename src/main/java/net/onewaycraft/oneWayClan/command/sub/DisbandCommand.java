package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.BannerSerializer;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class DisbandCommand implements SubCommand {

    private static final String CONFIRM_ARG = "confirmar";

    private final OneWayClan plugin;

    public DisbandCommand(OneWayClan plugin) {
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
        UUID clanId = clan.getId();
        String tag = clan.getTag();

        // Disbanding can't be undone: require "/cla destruir confirmar"
        if (args.length == 0 || !args[0].equalsIgnoreCase(CONFIRM_ARG)) {
            msg.send(player, "clan.disband.confirm", "{tag}", tag);
            return;
        }

        // Broadcast to all members before removing
        msg.broadcast(clan.getMembers().keySet(), "clan.disband.broadcast", "{tag}", tag);

        // Stop any pending async save from re-inserting the clan
        clan.markDeleted();

        // Remove all members from the player index and clear their transient state
        for (UUID memberUuid : clan.getMembers().keySet()) {
            plugin.getPlayerIndex().remove(memberUuid);
            plugin.clearPlayerState(memberUuid);
        }

        // Remove allies' references to this clan
        for (UUID allyId : clan.getAllies()) {
            plugin.getClanCache().get(allyId).ifPresent(allyClan -> {
                allyClan.getAllies().remove(clanId);
                allyClan.getChatAllies().remove(clanId);
                allyClan.markDirty();
            });
        }

        // Drop pending invites and alliance requests that point to this clan
        plugin.getInviteCache().removeInvitesForClan(clanId);
        AllianceCommand.clearPendingRequests(clanId);

        // Remove the base banner from the world
        removeBaseBanner(clan.getBase());

        // Remove from cache
        plugin.getClanCache().remove(clanId);

        // Delete from database (ordered after any save already queued)
        plugin.getClanRepository().deleteAsync(clanId);
    }

    private void removeBaseBanner(ClanBase base) {
        if (base == null) return;
        Location loc = base.toLocation(plugin.getServer());
        if (loc == null) return;
        // The base can be in another region: run on the thread that owns it (Folia-safe)
        SchedulerUtil.runAtLocation(plugin, loc, () -> {
            Block block = loc.getBlock();
            if (BannerSerializer.isBanner(block.getType())) {
                block.setType(Material.AIR);
            }
        });
    }

    @Override
    public String getName() {
        return "destruir";
    }

    @Override
    public String getUsage() {
        return "/cla destruir confirmar";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.LIDER;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.DISBAND;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        if (args.length == 1 && CONFIRM_ARG.startsWith(args[0].toLowerCase())) {
            return List.of(CONFIRM_ARG);
        }
        return Collections.emptyList();
    }
}
