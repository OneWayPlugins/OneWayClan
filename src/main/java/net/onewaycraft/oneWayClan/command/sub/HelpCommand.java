package net.onewaycraft.oneWayClan.command.sub;

import net.onewaycraft.oneWayClan.OneWayClan;
import net.onewaycraft.oneWayClan.command.SubCommand;
import net.onewaycraft.oneWayClan.model.ClanRole;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

public class HelpCommand implements SubCommand {

    private final OneWayClan plugin;

    public HelpCommand(OneWayClan plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Player player, String[] args) {
        MessageManager msg = plugin.getMessageManager();

        msg.send(player, "help.header");
        msg.send(player, "help.criar");
        msg.send(player, "help.destruir");
        msg.send(player, "help.convidar");
        msg.send(player, "help.aceitar");
        msg.send(player, "help.recusar");
        msg.send(player, "help.expulsar");
        msg.send(player, "help.sair");
        msg.send(player, "help.promover");
        msg.send(player, "help.rebaixar");
        msg.send(player, "help.base");
        msg.send(player, "help.chat");
        msg.send(player, "help.alianca");
        msg.send(player, "help.pvp");
        msg.send(player, "help.info");
        msg.send(player, "help.lista");
        msg.send(player, "help.bandeira");
        msg.send(player, "help.footer");
    }

    @Override
    public String getName() {
        return "ajuda";
    }

    @Override
    public String getUsage() {
        return "/cla ajuda";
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
