package net.onewaycraft.oneWayClan.integration;

import org.bukkit.entity.Player;
import org.mineacademy.chatcontrol.api.ChatControlAPI;
import org.mineacademy.chatcontrol.lib.exception.EventHandledException;
import org.mineacademy.chatcontrol.model.Checker;
import org.mineacademy.chatcontrol.model.db.PlayerCache;

/**
 * Applies ChatControl's mute state and chat rules to clan chat messages.
 *
 * <p>This class touches ChatControl types directly, so it must only be used after
 * checking that ChatControl is enabled (see {@link ChatControlHook#isModerationActive()}).</p>
 */
final class ChatControlModeration {

    private ChatControlModeration() {}

    static boolean isMuted(Player player) {
        PlayerCache cache = ChatControlAPI.getCache(player);
        return cache != null && cache.isMuted();
    }

    /**
     * Runs the message through ChatControl's checks (rules, anti-spam, ...).
     *
     * @return the message to send (possibly rewritten by a rule), or null if ChatControl blocked it
     */
    static String filter(Player player, String message) {
        try {
            Checker checker = ChatControlAPI.checkMessage(player, message);
            if (checker == null) {
                return message;
            }
            if (checker.isCancelledSilently()) {
                return null;
            }
            String filtered = checker.getMessage();
            return filtered != null ? filtered : message;
        } catch (EventHandledException blocked) {
            // ChatControl cancelled the message (and already told the player why)
            return null;
        }
    }
}
