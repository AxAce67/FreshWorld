package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig.With;
import sh.aki.freshworld.generate.Borders;
import sh.aki.freshworld.play.Landing;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Dim;
import sh.aki.freshworld.world.WorldFiles;
import sh.aki.freshworld.world.Worlds;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** What a reset does to the worlds, from the ones of before to new ones that only have to be generated. */
final class Steps {

    private final FreshWorldPlugin plugin;
    private final Path worldSettings;
    private final Ahead ahead;
    @FunctionalInterface
    interface Commit {
        boolean apply(Running r, Consumer<SetState> change);
    }

    private final Commit commit;
    private final Consumer<Running> open;
    private final BiConsumer<Running, Exception> failed;

    Steps(FreshWorldPlugin plugin, Path worldSettings, Ahead ahead, Commit commit, Consumer<Running> open,
          BiConsumer<Running, Exception> failed) {
        this.plugin = plugin;
        this.worldSettings = worldSettings;
        this.ahead = ahead;
        this.commit = commit;
        this.open = open;
        this.failed = failed;
    }

    /** Moves the players out and deletes the worlds. */
    void clear(Running r) throws IOException {
        List<World> worlds = r.worlds();
        for (World w : worlds) {
            for (Player p : List.copyOf(w.getPlayers())) {
                plugin.gate().sendAway(p);
            }
        }
        if (worlds.stream().anyMatch(w -> !w.getPlayers().isEmpty())) {
            throw new IOException("there are still players in the worlds");
        }
        ahead.unload(r);
        for (World w : worlds) {
            if (r.state.chunkyBorder) {
                Borders.removeFromChunky(w);
            }
            Worlds.keepSettings(w.getWorldFolder().toPath(), worldSettings);
            if (!Bukkit.unloadWorld(w, false)) {
                throw new IOException("the server did not unload " + w.getName());
            }
        }
        List<Path> folders = new ArrayList<>(r.state.now.folders());
        if (r.state.ahead == null) {
            folders.addAll(Ahead.folders(r.state));
        }
        List<Path> inUse = Worlds.loadedFolders();
        String key = r.state.key;
        r.busy = true;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            IOException problem = null;
            try {
                for (Path f : folders) {
                    WorldFiles.delete(f, key, inUse);
                }
            } catch (IOException e) {
                problem = e;
            }
            IOException result = problem;
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> cleared(r, result));
            }
        });
    }

    private void cleared(Running r, IOException problem) {
        r.busy = false;
        if (problem != null) {
            failed.accept(r, problem);
            return;
        }
        SetState s = r.state;
        if (s.ahead != null) {
            if (commit.apply(r, draft -> draft.phase = Phase.SWAPPING)) r.failures = 0;
        } else {
            made(r, new Batch(s.id, seed(r), r.set.radius()));
        }
    }

    /** Gives the next worlds the names of the deleted ones. */
    void swap(Running r) throws IOException {
        SetState s = r.state;
        for (Dim d : s.ahead.dims()) {
            Path from = Worlds.folder(d.worldName(s.ahead.name));
            Path to = Worlds.folder(d.worldName(s.id));
            if (!WorldFiles.marked(from, s.key) && !WorldFiles.marked(to, s.key)) {
                plugin.getLogger().warning("The world made ahead is gone, making all of them now: " + from);
                commit.apply(r, draft -> {
                    draft.ahead = null;
                    draft.aheadReady = false;
                    draft.phase = Phase.CLEARING;
                });
                return;
            }
            WorldFiles.rename(from, to, s.key);
        }
        made(r, s.ahead.renamed(s.id));
    }

    /** From here on the worlds of now are these, in folders that are there or not. */
    private void made(Running r, Batch worlds) {
        if (commit.apply(r, draft -> {
            draft.now = worlds;
            draft.ahead = null;
            draft.aheadReady = false;
            draft.season++;
            draft.chunkyBorder = false;
            draft.phase = Phase.CREATING;
        })) r.failures = 0;
    }

    /** For the next worlds of the set. */
    static long seed(Running r) {
        List<Long> seeds = r.set.seeds();
        return seeds.isEmpty() ? ThreadLocalRandom.current().nextLong() : seeds.get(r.state.season % seeds.size());
    }

    /** One world each time it is called, to spread the work. */
    void create(Running r) throws IOException {
        SetState s = r.state;
        for (Dim d : s.now.dims()) {
            String name = d.worldName(s.id);
            if (Bukkit.getWorld(name) != null) {
                continue;
            }
            if (Worlds.taken(name, s.key)) {
                throw new IOException("there is already another world " + name);
            }
            With with = plugin.settings().borderWith();
            if (r.set.border() && Borders.byChunky(with) && !s.chunkyBorder
                    && !commit.apply(r, draft -> draft.chunkyBorder = true)) return;
            Worlds.restoreSettings(Worlds.folder(name), name, worldSettings, s.key);
            World w = Worlds.open(name, d, s.now.seed, s.key);
            Map<String, String> rules = s.rules.get(d);
            Worlds.applyRules(w, rules != null ? rules : Worlds.rules(Bukkit.getWorlds().getFirst()));
            if (r.set.border()) {
                Borders.set(w, s.now.radius.get(d), with);
            }
            return;
        }
        r.busy = true;
        Landing.spawn(r.main(), s.now.radius.get(s.now.dims().iterator().next())).whenComplete((at, e) -> {
            r.busy = false;
            if (e != null) {
                failed.accept(r, new IOException("no place to arrive at: " + e));
                return;
            }
            at.getWorld().setSpawnLocation(at);
            if (!commit.apply(r, draft -> draft.phase = Phase.GENERATING)) return;
            StepCommands.run(plugin, r.state, plugin.settings().commands().created());
            if (!r.set.pregenerate()) open.accept(r);
        });
    }
}
