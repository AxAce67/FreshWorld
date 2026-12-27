package sh.aki.freshworld;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.reset.Running;

import java.util.Locale;
import java.util.Optional;

/**
 * For scoreboards and other plugins. {@code %freshworld_left%} is about the first worlds of the config,
 * {@code %freshworld_left_mining%} about those called mining. Loaded only when PlaceholderAPI is there.
 */
final class Placeholders extends PlaceholderExpansion {

    private final FreshWorldPlugin plugin;

    private Placeholders(FreshWorldPlugin plugin) {
        this.plugin = plugin;
    }

    static void add(FreshWorldPlugin plugin) {
        new Placeholders(plugin).register();
    }

    @Override
    public String getIdentifier() {
        return "freshworld";
    }

    @Override
    public String getAuthor() {
        return "AxAce67";
    }

    @Override
    public String getVersion() {
        return plugin.version();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer p, String params) {
        String[] parts = params.toLowerCase(Locale.ROOT).split("_", 2);
        Optional<Running> set = parts.length == 1 ? plugin.resets().all().stream().findFirst() : plugin.resets().get(parts[1]);
        if (set.isEmpty()) {
            return null;
        }
        Running r = set.get();
        long next = r.state().next;
        long left = Math.max(0, (next - System.currentTimeMillis()) / 1000);
        CommandSender reader = p != null && p.getPlayer() != null ? p.getPlayer() : Bukkit.getConsoleSender();
        Messages m = plugin.messages();
        return switch (parts[0]) {
            case "name" -> r.set().name();
            case "state" -> m.plain(m.languageOf(reader), switch (r.state().phase) {
                case NEW -> "placeholder.new";
                case OPEN -> "placeholder.open";
                default -> "placeholder.closed";
            });
            case "percent" -> Integer.toString(r.open() ? 100 : r.percent());
            case "season" -> Integer.toString(r.state().season);
            case "next" -> plugin.date(next);
            case "left" -> next == 0 ? "-" : m.time(reader, left);
            case "seconds" -> next == 0 ? "-1" : Long.toString(left);
            default -> null;
        };
    }
}
