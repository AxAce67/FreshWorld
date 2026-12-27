package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.world.Dim;
import sh.aki.freshworld.world.Space;
import sh.aki.freshworld.world.WorldFiles;
import sh.aki.freshworld.world.Worlds;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Makes the next worlds of a set under another name while players are still in the ones of now, so that a reset only has
 * to swap them. Whatever goes wrong here, the reset itself still comes and makes the worlds the usual way.
 */
final class Ahead {

    private static final long RETRY_MILLIS = 600_000;

    private final FreshWorldPlugin plugin;
    private final Path settings;
    private final Generation generation;
    private final Consumer<Running> save;

    /** @param settings where Paper's settings of the worlds are kept */
    Ahead(FreshWorldPlugin plugin, Path settings, Generation generation, Consumer<Running> save) {
        this.plugin = plugin;
        this.settings = settings;
        this.generation = generation;
        this.save = save;
    }

    static String name(String set) {
        return set + "_next";
    }

    /** Called every second while the set is open. */
    void step(Running r, long now) {
        SetState s = r.state;
        if (s.ahead != null && !wanted(r)) {
            drop(r);
            return;
        }
        if (s.aheadReady || now < r.aheadRetryAt || !wanted(r)) {
            return;
        }
        try {
            if (s.ahead != null) {
                make(r);
            } else if (s.next > 0 && s.next - now <= r.set.prepareAhead() * 1000) {
                begin(r);
            }
        } catch (IOException | RuntimeException e) {
            r.aheadRetryAt = now + RETRY_MILLIS;
            plugin.getLogger().warning("The next worlds of " + s.id + " are not made ahead for now: " + e.getMessage());
        }
    }

    /** Whether the config asks for worlds made ahead, and for those that there are, if any. */
    private static boolean wanted(Running r) {
        return r.set.prepareAhead() > 0 && (r.state.ahead == null || r.state.ahead.radius.equals(r.set.radius()));
    }

    /** Whether a reset can take the next worlds, done or not. */
    static boolean usable(Running r) {
        return r.state.ahead != null && wanted(r)
                && r.state.ahead.folders().stream().allMatch(f -> WorldFiles.marked(f, r.state.key));
    }

    private void begin(Running r) throws IOException {
        SetState s = r.state;
        for (Dim d : r.set.radius().keySet()) {
            String name = d.worldName(name(s.id));
            if (Worlds.taken(name, s.key)) {
                throw new IOException("there is already another world " + name);
            }
        }
        long needed = Space.needed(r.set.radius());
        long free = Space.free(Bukkit.getWorldContainer().toPath());
        if (free < needed) {
            throw new IOException("not enough space on the disk, it takes about " + Space.text(needed) + " and there are "
                    + Space.text(free));
        }
        // What is left of an earlier try has another seed.
        delete(r, () -> {
            s.ahead = new Batch(name(s.id), Steps.seed(r), r.set.radius());
            save.accept(r);
        });
    }

    /** One world each time it is called, to spread the work, then the terrain. */
    private void make(Running r) throws IOException {
        SetState s = r.state;
        for (Dim d : s.ahead.dims()) {
            if (s.ahead.world(d) == null) {
                String name = d.worldName(s.ahead.name);
                World now = s.now.world(d);
                if (now != null) {
                    // Some of them decide on the terrain.
                    Worlds.keepSettings(now.getWorldFolder().toPath(), settings);
                }
                Worlds.restoreSettings(Worlds.folder(name), d.worldName(s.id), settings, s.key);
                Worlds.open(name, d, s.ahead.seed, s.key);
                return;
            }
        }
        if (generation.idle() && !generation.next(r, s.ahead)) {
            unload(r);
            s.aheadReady = true;
            save.accept(r);
            plugin.getLogger().info("The next worlds of " + s.id + " are ready for the reset.");
        }
    }

    /** With all that is in them, for the reset to use. */
    void unload(Running r) throws IOException {
        for (Dim d : Dim.values()) {
            World w = Bukkit.getWorld(d.worldName(name(r.state.id)));
            if (w == null || !WorldFiles.marked(w.getWorldFolder().toPath(), r.state.key)) {
                continue;
            }
            for (Player p : List.copyOf(w.getPlayers())) {
                plugin.gate().sendAway(p);
            }
            if (!Bukkit.unloadWorld(w, true)) {
                throw new IOException("the server did not unload " + w.getName());
            }
        }
    }

    private void drop(Running r) {
        generation.stop(r, true);
        r.state.ahead = null;
        r.state.aheadReady = false;
        save.accept(r);
        try {
            unload(r);
            delete(r, () -> {
            });
        } catch (IOException e) {
            // They are deleted before the next ones are made.
            plugin.getLogger().warning("The next worlds of " + r.state.id + " are still there: " + e.getMessage());
        }
    }

    /** The folders with the names of the next worlds that this set made. */
    static List<Path> folders(SetState s) {
        return List.of(Dim.values()).stream().map(d -> Worlds.folder(d.worldName(name(s.id))))
                .filter(f -> WorldFiles.marked(f, s.key)).toList();
    }

    private void delete(Running r, Runnable then) {
        List<Path> folders = folders(r.state);
        List<Path> inUse = Worlds.loadedFolders();
        r.busy = true;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String problem = null;
            try {
                for (Path f : folders) {
                    WorldFiles.delete(f, r.state.key, inUse);
                }
            } catch (IOException e) {
                problem = e.getMessage();
            }
            String result = problem;
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    r.busy = false;
                    if (result == null) {
                        then.run();
                    } else {
                        r.aheadRetryAt = System.currentTimeMillis() + RETRY_MILLIS;
                        plugin.getLogger().warning("Could not delete the next worlds of " + r.state.id + ": " + result);
                    }
                });
            }
        });
    }
}
