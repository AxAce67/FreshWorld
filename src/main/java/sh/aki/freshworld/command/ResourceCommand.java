package sh.aki.freshworld.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.reset.Resets.Running;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** {@code /resource}: into the worlds, and back out from there. */
public final class ResourceCommand implements TabExecutor {

    private final FreshWorldPlugin plugin;

    public ResourceCommand(FreshWorldPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command command, String label, String[] args) {
        Messages m = plugin.messages();
        if (!(s instanceof Player p)) {
            m.send(s, "error.player-only");
            return true;
        }
        if (args.length == 0 && plugin.resets().of(p.getWorld()).isPresent()) {
            plugin.gate().leave(p);
            return true;
        }
        Optional<Running> r = args.length == 0 ? plugin.resets().all().stream().findFirst() : plugin.resets().get(args[0]);
        if (r.isEmpty()) {
            m.send(p, "error.no-set", args.length == 0 ? "" : args[0], String.join(", ", plugin.settings().sets().keySet()));
        } else {
            plugin.gate().enter(p, r.get());
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command command, String label, String[] args) {
        return args.length != 1 ? List.of() : plugin.settings().sets().keySet().stream()
                .filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
