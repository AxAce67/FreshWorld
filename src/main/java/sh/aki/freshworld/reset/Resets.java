package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.config.PluginConfig.With;
import sh.aki.freshworld.config.PluginConfig.WorldSet;
import sh.aki.freshworld.generate.Borders;
import sh.aki.freshworld.generate.ChunkyGenerator;
import sh.aki.freshworld.generate.Generator;
import sh.aki.freshworld.generate.ServerGenerator;
import sh.aki.freshworld.play.Landing;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Dim;
import sh.aki.freshworld.world.WorldFiles;
import sh.aki.freshworld.world.Worlds;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Takes each set of worlds through its steps: warn, empty, delete, make, generate, open. Every step is on disk before it
 * begins and can be done again, so a crash or restart in the middle goes on where it was.
 */
public final class Resets {

    /** A set with what is known about it only while the server runs. */
    public static final class Running {
        private WorldSet set;
        private final SetState state;
        private double percent;
        private Dim generating;
        private long warned = Long.MAX_VALUE;
        private boolean busy;
        private int failures;
        private long retryAt;
        private String problem;

        private Running(WorldSet set, SetState state) {
            this.set = set;
            this.state = state;
        }

        public WorldSet set() {
            return set;
        }

        public SetState state() {
            return state;
        }

        public boolean open() {
            return state.phase == Phase.OPEN;
        }

        /** Of all its worlds together, 0 to 100. */
        public int percent() {
            if (state.phase != Phase.GENERATING) {
                return 0;
            }
            double total = 0;
            double done = 0;
            for (Map.Entry<Dim, Integer> e : set.radius().entrySet()) {
                double area = (double) e.getValue() * e.getValue();
                total += area;
                done += state.generated.contains(e.getKey()) ? area : e.getKey() == generating ? area * percent / 100 : 0;
            }
            return (int) Math.min(99, 100 * done / total);
        }

        public String problem() {
            return problem;
        }

        public World world(Dim d) {
            return state.dims.contains(d) ? Bukkit.getWorld(d.worldName(state.id)) : null;
        }

        public List<World> worlds() {
            List<World> all = new ArrayList<>();
            for (Dim d : state.dims) {
                World w = world(d);
                if (w != null) {
                    all.add(w);
                }
            }
            return all;
        }

        /** Where players arrive: the overworld if there is one. */
        public World main() {
            return worlds().isEmpty() ? null : worlds().getFirst();
        }
    }

    /** Tries before a failure is reported, since a file may only be busy for a moment. */
    private static final int QUIET_FAILURES = 3;

    private final FreshWorldPlugin plugin;
    private final Path dir;
    private final Map<String, Running> sets = new LinkedHashMap<>();
    private Generator chunky;
    private Generator active;
    private Running generatingFor;

    public Resets(FreshWorldPlugin plugin) {
        this.plugin = plugin;
        this.dir = plugin.getDataFolder().toPath().resolve("data");
    }

    public Collection<Running> all() {
        return sets.values();
    }

    public Optional<Running> get(String id) {
        return Optional.ofNullable(sets.get(id));
    }

    /** The set a world belongs to. */
    public Optional<Running> of(World w) {
        return sets.values().stream().filter(r -> r.state.dims.stream().anyMatch(d -> d.worldName(r.state.id).equals(w.getName())))
                .findFirst();
    }

    /** Takes over the sets of the config, at the start and after a reload. */
    public void sync() {
        PluginConfig c = plugin.settings();
        sets.values().removeIf(r -> {
            boolean gone = !c.sets().containsKey(r.state.id);
            if (gone && r == generatingFor) {
                stopGenerating(false);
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
                    plugin.getLogger().severe("The worlds of " + s.id() + " are left alone, their file could not be read: " + e.getMessage());
                    continue;
                }
                sets.put(s.id(), r);
                if (r.state.phase == Phase.OPEN || r.state.phase == Phase.GENERATING) {
                    load(r);
                }
            }
            if (r.state.phase != Phase.NEW && !r.state.schedule.equals(s.scheduleText())) {
                plan(r, Instant.now());
                trySave(r);
            }
        }
    }

    private void load(Running r) {
        for (Dim d : List.copyOf(r.state.dims)) {
            String name = d.worldName(r.state.id);
            try {
                if (!WorldFiles.marked(Worlds.folder(name), r.state.key)) {
                    throw new IOException("its folder is missing or was not made by FreshWorld");
                }
                Worlds.open(name, d, r.state.seed, r.state.key);
            } catch (IOException | RuntimeException e) {
                r.problem = name + ": " + e.getMessage();
                plugin.getLogger().severe("Could not load the world " + name + ": " + e.getMessage());
            }
        }
    }

    /** Called every second. */
    public void tick() {
        long now = System.currentTimeMillis();
        for (Running r : List.copyOf(sets.values())) {
            if (r.busy || now < r.retryAt) {
                continue;
            }
            try {
                switch (r.state.phase) {
                    case NEW -> {
                    }
                    case OPEN -> waitForNext(r, now);
                    case CLEARING -> clear(r);
                    case CREATING -> create(r);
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
            begin(r);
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
        if (r.state.phase == Phase.CLEARING || r.state.phase == Phase.CREATING) {
            return "reset.running";
        }
        for (Dim d : r.set.radius().keySet()) {
            String name = d.worldName(r.state.id);
            if (Worlds.taken(name, r.state.key) || (Bukkit.getWorld(name) != null && !r.state.dims.contains(d))) {
                r.retryAt = System.currentTimeMillis() + 600_000;
                r.problem = name;
                plugin.getLogger().severe("There is already a world " + name + " that FreshWorld did not make. Nothing was "
                        + "deleted. Use another name in config.yml, or move that world away.");
                return "reset.taken";
            }
        }
        if (r == generatingFor) {
            stopGenerating(true);
        }
        boolean first = r.state.phase == Phase.NEW;
        for (Dim d : r.state.dims) {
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
        r.state.save(file(r.state.id));
        plugin.announcer().closing(r, first);
        run(r, plugin.settings().commands().closing());
        return null;
    }

    private void clear(Running r) throws IOException {
        List<World> worlds = r.worlds();
        for (World w : worlds) {
            for (Player p : List.copyOf(w.getPlayers())) {
                plugin.gate().sendAway(p);
            }
        }
        if (worlds.stream().anyMatch(w -> !w.getPlayers().isEmpty())) {
            throw new IOException("there are still players in the worlds");
        }
        Path keep = dir.resolve("world-settings");
        for (World w : worlds) {
            Worlds.keepSettings(w.getWorldFolder().toPath(), keep);
            if (!Bukkit.unloadWorld(w, false)) {
                throw new IOException("the server did not unload " + w.getName());
            }
        }
        List<Path> folders = r.state.dims.stream().map(d -> Worlds.folder(d.worldName(r.state.id))).toList();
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
            failed(r, problem);
            return;
        }
        SetState s = r.state;
        List<Long> seeds = r.set.seeds();
        s.seed = seeds.isEmpty() ? ThreadLocalRandom.current().nextLong() : seeds.get(s.season % seeds.size());
        s.season++;
        s.dims.clear();
        s.dims.addAll(r.set.radius().keySet());
        s.generated.clear();
        s.chunks = 0;
        s.phase = Phase.CREATING;
        r.failures = 0;
        trySave(r);
    }

    /** One world each time it is called, to spread the work. */
    private void create(Running r) throws IOException {
        SetState s = r.state;
        for (Dim d : s.dims) {
            String name = d.worldName(s.id);
            if (Bukkit.getWorld(name) != null) {
                continue;
            }
            if (Worlds.taken(name, s.key)) {
                throw new IOException("there is already another world " + name);
            }
            Worlds.restoreSettings(Worlds.folder(name), dir.resolve("world-settings"), s.key);
            World w = Worlds.open(name, d, s.seed, s.key);
            Map<String, String> rules = s.rules.get(d);
            Worlds.applyRules(w, rules != null ? rules : Worlds.rules(Bukkit.getWorlds().getFirst()));
            if (r.set.border() && r.set.radius().containsKey(d)) {
                Borders.set(w, r.set.radius().get(d), plugin.settings().borderWith());
            }
            return;
        }
        r.busy = true;
        Landing.spawn(r.main(), r.set.radius().getOrDefault(s.dims.iterator().next(), 64)).whenComplete((at, e) -> {
            r.busy = false;
            if (e != null) {
                failed(r, new IOException("no place to arrive at: " + e));
                return;
            }
            at.getWorld().setSpawnLocation(at);
            s.made = System.currentTimeMillis();
            run(r, plugin.settings().commands().created());
            if (r.set.pregenerate()) {
                s.phase = Phase.GENERATING;
                trySave(r);
            } else {
                open(r);
            }
        });
    }

    private void generate(Running r) throws IOException {
        if (generatingFor != null) {
            return; // one at a time
        }
        SetState s = r.state;
        Dim next = null;
        for (Dim d : s.dims) {
            if (!s.generated.contains(d) && r.set.radius().containsKey(d) && r.world(d) != null) {
                next = d;
                break;
            }
        }
        if (next == null) {
            open(r);
            return;
        }
        Dim d = next;
        boolean fresh = s.chunks == 0;
        s.chunks = Math.max(1, s.chunks);
        s.save(file(s.id));
        r.generating = d;
        r.percent = 0;
        generatingFor = r;
        active = generator(r);
        try {
            active.start(r.world(d), r.set.radius().get(d), fresh, percent -> r.percent = percent, () -> {
                generatingFor = null;
                r.generating = null;
                r.failures = 0;
                s.generated.add(d);
                s.chunks = 0;
                trySave(r);
            });
        } catch (RuntimeException e) {
            generatingFor = null;
            throw e;
        }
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
            trySave(r);
        });
    }

    private void stopGenerating(boolean forget) {
        if (active != null) {
            active.stop(forget);
        }
        if (generatingFor != null) {
            generatingFor.generating = null;
        }
        generatingFor = null;
        active = null;
    }

    /** Lets players in, also when not everything is generated yet. */
    public void open(Running r) {
        if (r == generatingFor) {
            stopGenerating(true);
        }
        r.state.phase = Phase.OPEN;
        r.failures = 0;
        r.problem = null;
        trySave(r);
        run(r, plugin.settings().commands().ready());
        plugin.announcer().ready(r);
        plugin.gate().opened(r);
    }

    /** Leaves out the next reset. False when none is planned. */
    public boolean skip(Running r) {
        if (r.state.next == 0) {
            return false;
        }
        plan(r, Instant.ofEpochMilli(r.state.next));
        trySave(r);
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

    private void run(Running r, List<String> commands) {
        for (String raw : commands) {
            String c = raw.replace("{set}", r.state.id).replace("{world}", Dim.NORMAL.worldName(r.state.id))
                    .replace("{nether}", Dim.NETHER.worldName(r.state.id)).replace("{end}", Dim.THE_END.worldName(r.state.id))
                    .replace("{season}", Integer.toString(r.state.season)).replace("{seed}", Long.toString(r.state.seed));
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c)) {
                    plugin.getLogger().warning("config.yml, commands: there is no command /" + c);
                }
            } catch (RuntimeException e) {
                plugin.getLogger().warning("config.yml, commands: /" + c + " failed: " + e);
            }
        }
    }

    private void trySave(Running r) {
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
        stopGenerating(false);
    }
}
