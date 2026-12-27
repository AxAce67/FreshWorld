package sh.aki.freshworld.play;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.plugin.Plugin;

/**
 * Turns players away at login, all but those who may go in at any time. Earlier in the login nobody's permissions are
 * known. Only registered while it is closed: newer versions of Paper hold back some features while anyone listens.
 */
final class Door implements Listener {

    private boolean closed;
    private Component why = Component.empty();

    void close(Plugin plugin, Component why) {
        this.why = why;
        if (!closed) {
            closed = true;
            Bukkit.getPluginManager().registerEvents(this, plugin);
        }
    }

    void open() {
        if (closed) {
            closed = false;
            HandlerList.unregisterAll(this);
        }
    }

    @EventHandler
    public void onLogin(PlayerLoginEvent e) {
        if (e.getResult() == PlayerLoginEvent.Result.ALLOWED && !e.getPlayer().hasPermission(Gate.BYPASS)) {
            e.disallow(PlayerLoginEvent.Result.KICK_OTHER, why);
        }
    }
}
