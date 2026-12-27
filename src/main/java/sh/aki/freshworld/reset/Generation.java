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
    private Batch batch;

    Generation(FreshWorldPlugin plugin, Consumer<Running> save) {
        this.plugin = plugin;
        this.save = save;
    }

    boolean idle() {
        return current == null;
    }

    /** Lets worlds that players wait for go first. */
    void pauseAhead() {
        if (current != null && batch != current.state.now) {
            stop(current, false);
        }
    }

    /** Starts with the first world of the batch that is not generated yet. False when there is none left. */
    boolean next(Running r, Batch b) {
        for (Dim d : b.dims()) {
            if (!b.generated.contains(d) && b.world(d) != null) {
                start(r, b, d);
                return true;
            }
        }
        return false;
    }

    private void start(Running r, Batch b, Dim d) {
        Generator g = generator(r, b);
        // Not 0 from here on, which tells after a restart that this world was begun.
        boolean fresh = b.chunks == 0;
        b.chunks = Math.max(1, b.chunks);
        save.accept(r);
        g.start(b.world(d), b.radius.get(d), fresh, b == r.state.ahead, percent -> b.percent = percent, () -> {
            clear();
            if (b == r.state.now) {
                r.failures = 0;
            }
            b.generated.add(d);
            b.chunks = 0;
            save.accept(r);
        });
        active = g;
        current = r;
        batch = b;
        b.generating = d;
        b.percent = 0;
    }

    private Generator generator(Running r, Batch b) {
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
        return new ServerGenerator(plugin, () -> b.chunks, n -> {
            b.chunks = Math.max(1, n);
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
        batch.generating = null;
        batch = null;
        current = null;
        active = null;
    }
}
