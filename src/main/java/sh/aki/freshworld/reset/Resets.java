package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.config.PluginConfig.With;
import sh.aki.freshworld.config.PluginConfig.WorldSet;
import sh.aki.freshworld.generate.Borders;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Dim;
import sh.aki.freshworld.world.Space;
import sh.aki.freshworld.world.WorldFiles;
import sh.aki.freshworld.world.Worlds;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Takes each set of worlds through its steps: warn, empty, delete, make, generate, open. Every step is on disk before it
 * begins and can be done again, so a crash or restart in the middle goes on where it was.
 */
public final class Resets {

    /** Tries before a failure is reported, since a file may only be busy for a moment. */
    private static final int QUIET_FAILURES = 3;

    private final FreshWorldPlugin plugin;
    private final Path dir;
    private final Map<String, Running> sets = new LinkedHashMap<>();
    private final Generation generation;
    private final Ahead ahead;
    private final Steps steps;

    public Resets(FreshWorldPlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("data");
        // Paper's settings for single worlds, from one world to the next.
        Path worldSettings = dir.resolve("world-settings");
        this.generation = new Generation(plugin, this::save);
        this.ahead = new Ahead(plugin, worldSettings, generation, this::save);
        this.steps = new Steps(plugin, worldSettings, ahead, this::commit, this::open, this::failed);
    }

    public Collection<Running> all() {
        return sets.values();
    }

    public Optional<Running> get(String id) {
        return Optional.ofNullable(sets.get(id));
    }

    /** The set a world belongs to. */
    public Optional<Running> of(World w) {
        return sets.values().stream()
                .filter(r -> r.state.now.dims().stream().anyMatch(d -> d.worldName(r.state.id).equals(w.getName())))
                .findFirst();
    }

    /** Whether it is made ahead, for the next reset. */
    public boolean isAhead(World w) {
        return sets.values().stream().anyMatch(r -> r.state.ahead != null && r.state.ahead.worlds().contains(w));
    }

    /** Takes over the sets of the config, at the start and after a reload. */
    public void sync() {
        PluginConfig c = plugin.settings();
        sets.values().removeIf(r -> {
            boolean gone = !c.sets().containsKey(r.state.id);
            if (gone) {
                generation.stop(r, false);
            }
            return gone;
        });
        for (WorldSet s : c.sets().values()) {
            Running r = sets.get(s.id());
            if (r != null) {
                r.set = s;
            } else {
                try {
                    r = new Running(s, SetState.load(s.id(), file(s.id())));
                } catch (IOException e) {
                    plugin.getLogger().severe("The worlds of " + s.id() + " are left alone, "
                            + "their file could not be read: " + e.getMessage());
                    continue;
                }
                addMissing(r);
                sets.put(s.id(), r);
                if (r.state.phase == Phase.OPEN || r.state.phase == Phase.GENERATING) {
                    load(r);
                }
            }
            if (r.state.phase != Phase.NEW) syncPlan(r);
        }
    }

    /** The files of 0.1.0 say nothing about the borders. What the config has is most likely what the worlds have. */
    private void addMissing(Running r) {
        Map<Dim, Integer> radius = r.state.now.radius;
        if (radius.containsValue(0)) {
            radius.replaceAll((d, blocks) -> r.set.radius().getOrDefault(d, 64));
            r.state.chunkyBorder = r.set.border() && Borders.byChunky(plugin.settings().borderWith());
        }
    }

    private void load(Running r) {
        for (Dim d : r.state.now.dims()) {
            String name = d.worldName(r.state.id);
            try {
                if (!WorldFiles.marked(Worlds.folder(name), r.state.key)) {
                    throw new IOException("its folder is missing or was not made by FreshWorld");
                }
                Worlds.open(name, d, r.state.now.seed, r.state.key);
            } catch (IOException | RuntimeException e) {
                r.problem = name + ": " + e.getMessage();
                plugin.getLogger().severe("Could not load the world " + name + ": " + e.getMessage());
            }
        }
    }

    /** Called every second. */
    public void tick() {
        long now = System.currentTimeMillis();
        boolean waiting = sets.values().stream().anyMatch(r -> r.state.phase != Phase.NEW && !r.open());
        if (waiting) {
            generation.pauseAhead();
        }
        for (Running r : List.copyOf(sets.values())) {
            if (r.busy || now < r.retryAt) {
                continue;
            }
            try {
                switch (r.state.phase) {
                    case NEW -> {
                    }
                    case OPEN -> {
                        waitForNext(r, now);
                        if (r.open() && !waiting) {
                            ahead.step(r, now);
                        }
                    }
                    case CLEARING -> steps.clear(r);
                    case SWAPPING -> steps.swap(r);
                    case CREATING -> steps.create(r);
                    case GENERATING -> generate(r);
                }
            } catch (IOException | RuntimeException e) {
                failed(r, e);
            }
        }
    }

    private boolean syncPlan(Running r) {
        String zone = plugin.settings().zone().getId();
        if (!r.state.schedule.equals(r.set.scheduleText())) {
            return commit(r, draft -> plan(r, draft, Instant.now()));
        }
        if (zone.equals(r.state.zone)) return true;
        long old = r.state.next;
        // Old files lack a zone. Preserve the planned instant, including manual skips.
        if (!commit(r, draft -> {
            draft.next = r.set.schedule().inZone(old, draft.zone, plugin.settings().zone(), Instant.now());
            draft.zone = zone;
        })) return false;
        if (old != r.state.next) plugin.getLogger().info(r.state.id + " reset moved from "
                + Instant.ofEpochMilli(old) + " to " + Instant.ofEpochMilli(r.state.next) + " (" + zone + ")");
        return true;
    }

    private void waitForNext(Running r, long now) throws IOException {
        if (!syncPlan(r)) return;
        if (r.state.next == 0) {
            return;
        }
        long left = r.state.next - now;
        if (left <= 0) {
            if (begin(r) != null && !r.problem.equals(r.told)) {
                r.told = r.problem;
                plugin.announcer().failed(r, r.problem);
            }
            return;
        }
        r.warnings.poll(left, plugin.settings().warnings())
                .ifPresent(seconds -> plugin.announcer().warning(r, seconds));
    }

    private void plan(Running r, SetState draft, Instant from) {
        draft.schedule = r.set.scheduleText();
        draft.zone = plugin.settings().zone().getId();
        draft.next = r.set.schedule().next(from, plugin.settings().zone()).map(Instant::toEpochMilli).orElse(0L);
    }

    /** Starts a reset, or makes the worlds for the first time. @return why not, as a message key, or null */
    public String begin(Running r) throws IOException {
        if (r.busy || r.state.phase != Phase.NEW && !r.open() && r.state.phase != Phase.GENERATING) {
            return "reset.running";
        }
        for (Dim d : r.set.radius().keySet()) {
            String name = d.worldName(r.state.id);
            if (Worlds.taken(name, r.state.key) || (Bukkit.getWorld(name) != null && !r.state.now.dims().contains(d))) {
                r.retryAt = System.currentTimeMillis() + 600_000;
                r.problem = name;
                plugin.getLogger().severe("There is already a world " + name + " that FreshWorld did not make. Nothing was "
                        + "deleted. Use another name in config.yml, or move that world away.");
                return "reset.taken";
            }
        }
        boolean swap = Ahead.usable(r);
        if (!swap && r.set.pregenerate() && !enoughSpace(r)) {
            r.retryAt = System.currentTimeMillis() + 600_000;
            r.problem = "not enough space on the disk, it takes about " + Space.text(r.needed) + " and there are "
                    + Space.text(r.free);
            plugin.getLogger().severe("The reset of " + r.state.id + " does not begin: " + r.problem + ". Nothing was deleted.");
            return "reset.no-space";
        }
        boolean first = r.state.phase == Phase.NEW;
        r.state.commit(file(r.state.id), draft -> {
            if (!swap) {
                draft.ahead = null;
                draft.aheadReady = false;
            }
            for (Dim d : draft.now.dims()) {
                World w = r.world(d);
                if (w != null) draft.rules.put(d, Worlds.rules(w));
            }
            plan(r, draft, Instant.now());
            draft.phase = Phase.CLEARING;
        });
        r.warnings.reset();
        generation.stop(r, true);
        r.failures = 0;
        r.retryAt = 0;
        r.problem = null;
        r.told = null;
        plugin.announcer().closing(r, first);
        StepCommands.run(plugin, r.state, plugin.settings().commands().closing());
        return null;
    }

    /** With what the deleted worlds make free. */
    private static boolean enoughSpace(Running r) throws IOException {
        r.needed = Space.needed(r.set.radius());
        r.free = Space.free(Bukkit.getWorldContainer().toPath()) + Space.size(r.state.now.folders())
                + Space.size(Ahead.folders(r.state));
        return r.free >= r.needed;
    }

    private void generate(Running r) throws IOException {
        if (!r.set.pregenerate() || generation.idle() && !generation.next(r, r.state.now)) {
            open(r);
        }
    }

    /** Lets players in, also when not everything is generated yet. */
    public boolean open(Running r) {
        if (!commit(r, draft -> draft.phase = Phase.OPEN)) return false;
        generation.stop(r, true);
        r.failures = 0;
        r.problem = null;
        StepCommands.run(plugin, r.state, plugin.settings().commands().ready());
        plugin.announcer().ready(r);
        plugin.gate().opened(r);
        return true;
    }

    /** Leaves out the next reset. False when none is planned. */
    public boolean skip(Running r) {
        if (r.state.next == 0) {
            return false;
        }
        return commit(r, draft -> plan(r, draft, Instant.ofEpochMilli(r.state.next)));
    }

    private boolean commit(Running r, java.util.function.Consumer<SetState> change) {
        try {
            long before = r.state.next;
            r.state.commit(file(r.state.id), change);
            if (r.state.next != before) r.warnings.reset();
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not commit " + r.state.id + ": " + e);
            failed(r, e);
            return false;
        }
    }

    private void failed(Running r, Exception e) {
        r.failures++;
        r.retryAt = System.currentTimeMillis() + (r.failures < QUIET_FAILURES ? 5_000 : 60_000);
        String text = e.getMessage() == null ? e.toString() : e.getMessage();
        if (r.failures == QUIET_FAILURES) {
            r.problem = text;
            plugin.getLogger().severe("The reset of " + r.state.id + " does not go on, trying again every minute: " + text);
            plugin.announcer().failed(r, text);
        }
    }

    public void save(Running r) {
        try {
            r.state.save(file(r.state.id));
        } catch (IOException e) {
            plugin.getLogger().severe("Could not write " + file(r.state.id) + ": " + e);
        }
    }

    private Path file(String id) {
        return dir.resolve(id + ".yml");
    }

    public void close() {
        generation.close();
    }
}
