package net.onewaycraft.oneWayClan.listener;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.sub.BaseCommand;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.UUID;

/**
 * Listens for player movement to cancel pending base teleports.
 * Only cancels on actual block movement (not just head rotation).
 */
public class PlayerMoveListener implements Listener {

    private final OneWayClan plugin;

    public PlayerMoveListener(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();

        // Quick check: skip if no pending teleport
        if (!BaseCommand.hasPendingTeleport(playerUuid)) {
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();

        // Only cancel on actual block movement (not head rotation)
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }

        // Player moved - cancel the teleport
        BaseCommand.cancelTeleport(playerUuid);

        MessageManager msg = plugin.getMessageManager();
        msg.send(player, "clan.base.teleport-cancelled");
    }
}
