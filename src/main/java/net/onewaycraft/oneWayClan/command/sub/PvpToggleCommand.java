package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PvpToggleCommand implements SubCommand {

    private final OneWayClan plugin;

    public PvpToggleCommand(OneWayClan plugin) {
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

        boolean newState = !clan.isPvpEnabled();
        clan.setPvpEnabled(newState);
        clan.markDirty();

        plugin.getClanRepository().saveAsync(clan);

        String stateKey = newState ? "clan.pvp.enabled" : "clan.pvp.disabled";
        msg.broadcast(clan.getMembers().keySet(), stateKey);
    }

    @Override
    public String getName() {
        return "pvp";
    }

    @Override
    public String getUsage() {
        return "/cla pvp";
    }

    @Override
    public ClanRole getMinimumRole() {
        return ClanRole.SUBLIDER;
    }

    @Override
    public ConfigManager.Permission getPermission() {
        return ConfigManager.Permission.TOGGLE_PVP;
    }

    @Override
    public boolean requiresClan() {
        return true;
    }

    @Override
    public List<String> tabComplete(Player player, String[] args) {
        return Collections.emptyList();
    }
}
