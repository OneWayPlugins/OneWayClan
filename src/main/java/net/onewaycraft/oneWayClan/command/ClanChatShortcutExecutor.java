package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.listener.ChatListener;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /cc <mensagem> - Sends a single message to the clan chat
 * without toggling clan chat mode on/off.
 */
public class ClanChatShortcutExecutor implements CommandExecutor {

    private final OneWayClan plugin;

    public ClanChatShortcutExecutor(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando so pode ser usado por jogadores.");
            return true;
        }

        if (args.length == 0) {
            MessageManager msg = plugin.getMessageManager();
            msg.send(player, "clan.chat.cc-usage");
            return true;
        }

        // Join all args into a single message
        String message = String.join(" ", args);

        // Use the ChatListener's static method to send directly
        ChatListener.sendDirectMessage(plugin, player, message);

        return true;
    }
}
