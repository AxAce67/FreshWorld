package sh.aki.freshworld.command;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.reset.Running;
import sh.aki.freshworld.reset.SetState;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Space;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** {@code /freshworld}, for the admins. */
public final class FreshWorldCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("status", "create", "reset", "skip", "open", "discord", "reload", "help");
    private static final List<String> WITH_SET = List.of("create", "reset", "skip", "open");

    private final FreshWorldPlugin plugin;

    public FreshWorldCommand(FreshWorldPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command command, String label, String[] args) {
        Messages m = plugin.messages();
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        if (WITH_SET.contains(sub)) {
            Optional<Running> r = args.length > 1 ? plugin.resets().get(args[1])
                    : plugin.resets().all().size() == 1 ? plugin.resets().all().stream().findFirst() : Optional.empty();
            if (r.isEmpty()) {
                m.send(s, "error.no-set", args.length > 1 ? args[1] : "", String.join(", ", plugin.settings().sets().keySet()));
                return true;
            }
            withSet(s, sub, r.get(), args.length > 2 && args[2].equalsIgnoreCase("confirm"));
            return true;
        }
        switch (sub) {
            case "status" -> status(s);
            case "help" -> help(s);
            case "discord" -> {
                if (plugin.settings().discord().webhook().isEmpty()) {
                    m.send(s, "discord-test.off");
                } else {
                    plugin.discord().test().thenAccept(ok -> Bukkit.getScheduler().runTask(plugin,
                            () -> m.send(s, ok ? "discord-test.done" : "discord-test.failed")));
                }
            }
            case "reload" -> {
                if (!plugin.reload()) {
                    m.send(s, "reload.failed");
                } else if (plugin.settings().problems().isEmpty()) {
                    plugin.messages().send(s, "reload.done");
                } else {
                    plugin.messages().send(s, "reload.warnings", plugin.settings().problems().size());
                }
            }
            default -> m.send(s, "error.unknown", args[0]);
        }
        return true;
    }

    private void withSet(CommandSender s, String sub, Running r, boolean confirmed) {
        Messages m = plugin.messages();
        SetState state = r.state();
        String name = r.set().name();
        switch (sub) {
            case "create", "reset" -> {
                boolean isNew = state.phase == Phase.NEW;
                if (sub.equals("create") && !isNew) {
                    m.send(s, "create.exists", name, state.id);
                } else if (!isNew && !confirmed) {
                    m.send(s, "reset.confirm", name,
                            String.join(", ", state.now.dims().stream().map(d -> d.worldName(state.id)).toList()), state.id);
                } else {
                    begin(s, r);
                }
            }
            case "skip" -> {
                long before = state.next;
                if (plugin.resets().skip(r)) {
                    m.send(s, state.next == 0 ? "skip.none" : "skip.done", name, plugin.date(before), plugin.date(state.next));
                } else {
                    if (before != 0) m.send(s, "state.failed");
                    else m.send(s, "skip.none", name);
                }
            }
            default -> {
                if (state.phase != Phase.GENERATING) {
                    m.send(s, state.phase == Phase.OPEN ? "open.already" : "open.not-yet", name);
                } else {
                    if (!plugin.resets().open(r)) m.send(s, "state.failed");
                }
            }
        }
    }

    private void begin(CommandSender s, Running r) {
        Messages m = plugin.messages();
        try {
            String why = plugin.resets().begin(r);
            if (why != null) {
                m.send(s, why, r.set().name(), r.problem() == null ? "" : r.problem(),
                        Space.text(r.needed()), Space.text(r.free()));
            }
        } catch (IOException e) {
            plugin.getLogger().severe("Could not begin the reset of " + r.state().id + ": " + e);
            m.send(s, "reset.failed");
        }
    }

    private void status(CommandSender s) {
        Messages m = plugin.messages();
        m.send(s, "status.header", plugin.resets().all().size());
        for (Running r : plugin.resets().all()) {
            SetState state = r.state();
            Component phase = switch (state.phase) {
                case NEW -> m.get(s, "status.new", state.id);
                case OPEN -> m.get(s, "status.open", state.season);
                case CLEARING -> m.get(s, "status.clearing");
                case SWAPPING, CREATING -> m.get(s, "status.creating");
                case GENERATING -> m.get(s, "status.generating", r.percent(), state.id);
            };
            long left = (state.next - System.currentTimeMillis()) / 1000;
            Component next = state.next == 0 ? m.get(s, "status.never")
                    : m.get(s, "status.next", plugin.date(state.next), m.time(s, Math.max(0, left)));
            m.send(s, "status.entry", r.set().name(), phase, next);
            int ahead = r.aheadPercent();
            if (ahead >= 0) {
                m.send(s, ahead == 100 ? "status.ahead-ready" : "status.ahead", ahead);
            }
            if (r.problem() != null) {
                m.send(s, "status.problem", r.problem());
            }
        }
    }

    private void help(CommandSender s) {
        Messages m = plugin.messages();
        m.send(s, "help.header", plugin.version());
        for (String key : List.of("help.status", "help.create", "help.reset", "help.skip", "help.open", "help.discord",
                "help.reload", "help.resource")) {
            m.send(s, key);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command command, String label, String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> all = args.length == 1 ? SUBS
                : args.length == 2 && WITH_SET.contains(args[0].toLowerCase(Locale.ROOT))
                ? List.copyOf(plugin.settings().sets().keySet())
                : List.of();
        return all.stream().filter(x -> x.startsWith(typed)).toList();
    }
}
