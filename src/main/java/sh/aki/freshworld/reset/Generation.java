package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig.With;
import sh.aki.freshworld.generate.ChunkyGenerator;
import sh.aki.freshworld.generate.Generator;
import sh.aki.freshworld.generate.ServerGenerator;
import sh.aki.freshworld.world.Dim;

import java.util.function.Consumer;

/** Generates the worlds of the sets, one world at a time, with Chunky or the server itself. */
final class Generation {

    private final FreshWorldPlugin plugin;
    private final Consumer<Running> save;
    /** Kept, since it listens to Chunky from when it is made and older versions of Chunky cannot undo that. */
    private Generator chunky;
    private Generator active;
    private Running current;

    Generation(FreshWorldPlugin plugin, Consumer<Running> save) {
        this.plugin = plugin;
        this.save = save;
    }

    boolean idle() {
        return current == null;
    }

    /** Starts with the first world of the set that is not generated yet. False when there is none left. */
    boolean next(Running r) {
        SetState s = r.state;
        for (Dim d : s.dims) {
            if (!s.generated.contains(d) && r.set.radius().containsKey(d) && r.world(d) != null) {
                start(r, d);
                return true;
            }
        }
        return false;
    }

    private void start(Running r, Dim d) {
        SetState s = r.state;
        Generator g = generator(r);
        // Not 0 from here on, which tells after a restart that this world was begun.
        boolean fresh = s.chunks == 0;
        s.chunks = Math.max(1, s.chunks);
        save.accept(r);
        g.start(r.world(d), r.set.radius().get(d), fresh, percent -> r.percent = percent, () -> {
            clear();
            r.failures = 0;
            s.generated.add(d);
            s.chunks = 0;
            save.accept(r);
        });
        active = g;
        current = r;
        r.generating = d;
        r.percent = 0;
    }

    private Generator generator(Running r) {
        With with = plugin.settings().generateWith();
        if (with != With.SERVER && Bukkit.getPluginManager().isPluginEnabled("Chunky")) {
            if (chunky == null) {
                chunky = ChunkyGenerator.find(plugin);
            }
            if (chunky != null) {
                return chunky;
            }
        }
        if (with == With.CHUNKY) {
            throw new IllegalStateException("config.yml wants Chunky, but it is not running");
        }
        return new ServerGenerator(plugin, () -> r.state.chunks, n -> {
            r.state.chunks = Math.max(1, n);
            save.accept(r);
        });
    }

    /** Stops if it is this set's turn, for good when {@code forget} is set. */
    void stop(Running r, boolean forget) {
        if (r == current) {
            active.stop(forget);
            clear();
        }
    }

    void close() {
        if (current != null) {
            stop(current, false);
        }
    }

    private void clear() {
        current.generating = null;
        current = null;
        active = null;
    }
}
