package net.onewaycraft.oneWayClan.command;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.sub.*;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanMember;
import net.onewaycraft.oneWayClan.model.ClanRole;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ClanCommandExecutor implements CommandExecutor {

    private final OneWayClan plugin;
    private final LinkedHashMap<String, SubCommand> subCommands = new LinkedHashMap<>();

    public ClanCommandExecutor(OneWayClan plugin) {
        this.plugin = plugin;
        registerSubCommands();
    }

    private void registerSubCommands() {
        register(new CreateCommand(plugin));
        register(new DisbandCommand(plugin));
        register(new InviteCommand(plugin));
        register(new AcceptCommand(plugin));
        register(new DenyCommand(plugin));
        register(new KickCommand(plugin));
        register(new LeaveCommand(plugin));
        register(new PromoteCommand(plugin));
        register(new DemoteCommand(plugin));
        register(new BaseCommand(plugin));
        register(new ChatCommand(plugin));
        register(new AllianceCommand(plugin));
        register(new PvpToggleCommand(plugin));
        register(new InfoCommand(plugin));
        register(new ListCommand(plugin));
        register(new HelpCommand(plugin));
    }

    private void register(SubCommand subCommand) {
        subCommands.put(subCommand.getName(), subCommand);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando so pode ser usado por jogadores.");
            return true;
        }

        if (args.length == 0) {
            subCommands.get("ajuda").execute(player, new String[0]);
            return true;
        }

        String subName = args[0].toLowerCase();
        SubCommand subCommand = subCommands.get(subName);

        if (subCommand == null) {
            plugin.getMessageManager().send(player, "command.unknown-subcommand",
                    "{subcommand}", subName);
            return true;
        }

        UUID playerUuid = player.getUniqueId();
        boolean inClan = plugin.getPlayerIndex().isInClan(playerUuid);

        if (subCommand.requiresClan() && !inClan) {
            plugin.getMessageManager().send(player, "command.not-in-clan");
            return true;
        }

        if (subCommand.requiresClan() && subCommand.getMinimumRole() != null) {
            Optional<UUID> clanIdOpt = plugin.getPlayerIndex().getClanId(playerUuid);
            if (clanIdOpt.isPresent()) {
                Optional<Clan> clanOpt = plugin.getClanCache().get(clanIdOpt.get());
                if (clanOpt.isPresent()) {
                    Optional<ClanMember> memberOpt = clanOpt.get().getMemberByUuid(playerUuid);
                    if (memberOpt.isPresent()) {
                        ClanRole playerRole = memberOpt.get().getRole();
                        if (!playerRole.isAtLeast(subCommand.getMinimumRole())) {
                            plugin.getMessageManager().send(player, "command.no-permission");
                            return true;
                        }
                    }
                }
            }
        }

        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        subCommand.execute(player, subArgs);
        return true;
    }

    public Collection<SubCommand> getSubCommands() {
        return subCommands.values();
    }

    public Map<String, SubCommand> getSubCommandMap() {
        return subCommands;
    }
}
