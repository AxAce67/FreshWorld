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
        this.steps = new Steps(plugin, worldSettings, ahead, this::save, this::open, this::failed);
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
            if (r.state.phase != Phase.NEW && !r.state.schedule.equals(s.scheduleText())) {
                plan(r, Instant.now());
                save(r);
            }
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

    private void waitForNext(Running r, long now) throws IOException {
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
        long due = Long.MAX_VALUE;
        for (long w : plugin.settings().warnings()) {
            if (left <= w * 1000) {
                due = w;
            }
        }
        if (due < r.warned) {
            boolean first = r.warned == Long.MAX_VALUE;
            r.warned = due;
            // Checked once a second, so it is always a moment late: still say "1 hour" and not "59 minutes 59 seconds".
            // After a restart or a new plan the time of a warning may be long over.
            boolean onTime = due * 1000 - left < 5000;
            if (!first || onTime) {
                plugin.announcer().warning(r, onTime ? due : Math.round(left / 1000.0));
            }
        } else if (r.warned == Long.MAX_VALUE) {
            r.warned = Long.MAX_VALUE - 1;
        }
    }

    private void plan(Running r, Instant from) {
        r.state.schedule = r.set.scheduleText();
        r.state.next = r.set.schedule().next(from, plugin.settings().zone()).map(Instant::toEpochMilli).orElse(0L);
        r.warned = Long.MAX_VALUE;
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
        generation.stop(r, true);
        if (!swap) {
            r.state.ahead = null;
            r.state.aheadReady = false;
        }
        boolean first = r.state.phase == Phase.NEW;
        for (Dim d : r.state.now.dims()) {
            World w = r.world(d);
            if (w != null) {
                r.state.rules.put(d, Worlds.rules(w));
            }
        }
        plan(r, Instant.now());
        r.state.phase = Phase.CLEARING;
        r.failures = 0;
        r.retryAt = 0;
        r.problem = null;
        r.told = null;
        r.state.save(file(r.state.id));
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
        if (generation.idle() && !generation.next(r, r.state.now)) {
            open(r);
        }
    }

    /** Lets players in, also when not everything is generated yet. */
    public void open(Running r) {
        generation.stop(r, true);
        r.state.phase = Phase.OPEN;
        r.failures = 0;
        r.problem = null;
        save(r);
        StepCommands.run(plugin, r.state, plugin.settings().commands().ready());
        plugin.announcer().ready(r);
        plugin.gate().opened(r);
    }

    /** Leaves out the next reset. False when none is planned. */
    public boolean skip(Running r) {
        if (r.state.next == 0) {
            return false;
        }
        plan(r, Instant.ofEpochMilli(r.state.next));
        save(r);
        return true;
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
