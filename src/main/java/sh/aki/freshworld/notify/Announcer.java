package sh.aki.freshworld.notify;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.reset.Resets.Running;

/** Tells the players, and Discord, what happens to a set of worlds. */
public final class Announcer {

    private final FreshWorldPlugin plugin;
    private final Discord discord;

    public Announcer(FreshWorldPlugin plugin, Discord discord) {
        this.plugin = plugin;
        this.discord = discord;
    }

    public void warning(Running r, long seconds) {
        Messages m = plugin.messages();
        for (Player p : Bukkit.getOnlinePlayers()) {
            m.send(p, "announce.warning", r.set().name(), m.time(p, seconds));
        }
        m.send(Bukkit.getConsoleSender(), "announce.warning", r.set().name(), m.time(Bukkit.getConsoleSender(), seconds));
        discord.post(Discord.Color.YELLOW, true, "discord.warning", r.set().name(), stamp(r.state().next));
    }

    public void closing(Running r, boolean first) {
        all(first ? "announce.creating" : "announce.closing", r);
        discord.follow(r, first ? "discord.creating" : "discord.closing");
    }

    public void ready(Running r) {
        all(r.state().next == 0 ? "announce.ready" : "announce.ready-until", r);
        discord.finish(r);
        discord.post(Discord.Color.GREEN, true, r.state().next == 0 ? "discord.ready" : "discord.ready-until", r.set().name(),
                r.state().season, stamp(r.state().next));
    }

    public void failed(Running r, String why) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission(FreshWorldPlugin.ADMIN)) {
                plugin.messages().send(p, "announce.failed", r.set().name(), why);
            }
        }
        discord.post(Discord.Color.RED, false, "discord.failed", r.set().name());
    }

    private void all(String key, Running r) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.messages().send(p, key, r.set().name(), plugin.date(r.state().next), r.state().id);
        }
        plugin.messages().send(Bukkit.getConsoleSender(), key, r.set().name(), plugin.date(r.state().next), r.state().id);
    }

    /** Discord shows this in the reader's own time zone. */
    private static String stamp(long millis) {
        return millis == 0 ? "-" : "<t:" + millis / 1000 + ":f>";
    }
}
