package net.onewaycraft.oneWayClan.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ClanTabCompleter implements TabCompleter {

    private final Map<String, SubCommand> subCommands;

    public ClanTabCompleter(ClanCommandExecutor executor) {
        this.subCommands = executor.getSubCommandMap();
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return subCommands.keySet().stream()
                    .filter(name -> name.startsWith(partial))
                    .toList();
        }

        if (args.length >= 2) {
            String subName = args[0].toLowerCase();
            SubCommand subCommand = subCommands.get(subName);
            if (subCommand != null) {
                String[] subArgs = new String[args.length - 1];
                System.arraycopy(args, 1, subArgs, 0, subArgs.length);
                return subCommand.tabComplete(player, subArgs);
            }
        }

        return Collections.emptyList();
    }
}
