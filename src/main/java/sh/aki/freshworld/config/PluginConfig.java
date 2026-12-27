package sh.aki.freshworld.config;

import org.bukkit.configuration.ConfigurationSection;
import sh.aki.freshworld.world.Dim;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** The parsed and validated config. Problems become warnings instead of failing the load. */
public record PluginConfig(String language, ZoneId zone, Map<String, WorldSet> sets, Entry entry, With generateWith,
                           With borderWith, List<Long> warnings, Discord discord, Commands commands, List<String> problems) {

    /**
     * Worlds that belong together and are reset at the same time.
     *
     * @param name         what players read, the id if there is none
     * @param prepareAhead how many seconds before a reset the next worlds are begun, or 0 to make them only then
     */
    public record WorldSet(String id, String name, Schedule schedule, String scheduleText,
                           Map<Dim, Integer> radius, List<Long> seeds, boolean pregenerate, boolean border, long prepareAhead) {
    }

    /**
     * How players get in.
     *
     * @param onJoin   everyone who joins the server goes straight there, for a server that is only for resources
     * @param kick     with {@code onJoin}: nobody may join until the worlds are ready, instead of waiting in the main world
     * @param random   a random place each time, not always the spawn
     * @param waitSeconds standing still before {@code /resource} moves a player
     */
    public record Entry(boolean onJoin, boolean kick, boolean random, int waitSeconds) {
    }

    public enum With { AUTO, CHUNKY, SERVER }

    public record Discord(String webhook, String language, String mention, boolean progress) {
    }

    /** Console commands to run at each step. */
    public record Commands(List<String> closing, List<String> created, List<String> ready) {
    }

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final Pattern WEBHOOK = Pattern.compile(
            "https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/(?:v\\d+/)?webhooks/\\d+/[\\w-]+");
    private static final Pattern MENTION = Pattern.compile("|@everyone|@here|<@&\\d+>");
    /** The farthest a world border can be. */
    private static final int MAX_RADIUS = 29_999_984;

    public static PluginConfig parse(ConfigurationSection c) {
        List<String> problems = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        String zoneName = c.getString("time-zone", "").trim();
        if (!zoneName.isEmpty()) {
            try {
                zone = ZoneId.of(zoneName);
            } catch (DateTimeException e) {
                problems.add("time-zone: unknown, using " + zone + ": " + zoneName);
            }
        }
        Map<String, WorldSet> sets = new LinkedHashMap<>();
        ConfigurationSection worlds = c.getConfigurationSection("worlds");
        if (worlds != null) {
            for (String id : worlds.getKeys(false)) {
                ConfigurationSection s = worlds.getConfigurationSection(id);
                if (!ID.matcher(id).matches()) {
                    problems.add("worlds." + id + ": left out, a name can only have a-z, 0-9, _ and -");
                } else if (s == null) {
                    problems.add("worlds." + id + ": left out, it has no settings");
                } else {
                    sets.put(id, set(id, s, problems));
                }
            }
        }
        if (sets.isEmpty()) {
            problems.add("worlds: there is none, so nothing is reset");
        }
        // "a" and "a_nether" would both want the world a_nether.
        Map<String, String> owner = new LinkedHashMap<>();
        for (WorldSet s : List.copyOf(sets.values())) {
            for (Dim d : s.radius().keySet()) {
                for (String world : s.prepareAhead() == 0 ? List.of(d.worldName(s.id()))
                        : List.of(d.worldName(s.id()), d.worldName(s.id() + "_next"))) {
                    String other = owner.putIfAbsent(world, s.id());
                    if (other != null) {
                        problems.add("worlds." + s.id() + ": left out, " + other + " already has the world " + world);
                        sets.remove(s.id());
                    }
                }
            }
        }
        int wait = c.getInt("entry.wait", 3);
        if (wait < 0 || wait > 60) {
            problems.add("entry.wait must be 0-60, got " + wait);
            wait = Math.clamp(wait, 0, 60);
        }
        Entry entry = new Entry(choice(c, "entry.mode", List.of("command", "join"), problems).equals("join"),
                choice(c, "entry.while-preparing", List.of("wait", "kick"), problems).equals("kick"),
                choice(c, "entry.place", List.of("random", "spawn"), problems).equals("random"), wait);
        return new PluginConfig(c.getString("language", "auto"), zone, Collections.unmodifiableMap(sets), entry,
                with(c, "pregenerate-with", problems), with(c, "border-with", problems), warnings(c, problems),
                discord(c, problems), new Commands(commands(c, "commands.closing"), commands(c, "commands.created"),
                commands(c, "commands.ready")), List.copyOf(problems));
    }

    private static WorldSet set(String id, ConfigurationSection s, List<String> problems) {
        String at = "worlds." + id + ".";
        String text = s.getString("schedule", "never").trim();
        Schedule schedule;
        try {
            schedule = Schedule.parse(text);
        } catch (IllegalArgumentException e) {
            problems.add(at + "schedule: no resets until it is right, " + e.getMessage());
            schedule = new Schedule.Never();
            text = "never";
        }
        Map<Dim, Integer> radius = new EnumMap<>(Dim.class);
        for (String raw : s.isList("dimensions") ? s.getStringList("dimensions") : List.of("normal", "nether", "the_end")) {
            Dim.parse(raw).ifPresentOrElse(d -> radius.put(d, switch (d) {
                case NORMAL -> radius(s, at, "radius", 2000, problems);
                case NETHER -> radius(s, at, "nether-radius", 1000, problems);
                case THE_END -> radius(s, at, "end-radius", 1000, problems);
            }), () -> problems.add(at + "dimensions: unknown: " + raw));
        }
        if (radius.isEmpty()) {
            problems.add(at + "dimensions: none, using normal");
            radius.put(Dim.NORMAL, radius(s, at, "radius", 2000, problems));
        }
        List<Long> seeds = new ArrayList<>();
        List<String> given = s.isList("seeds") ? s.getStringList("seeds") : List.of();
        for (String raw : given) {
            try {
                seeds.add(Long.parseLong(raw.trim()));
            } catch (NumberFormatException e) {
                problems.add(at + "seeds: not a whole number: " + raw);
            }
        }
        boolean pregenerate = s.getBoolean("pregenerate", true);
        long ahead = 0;
        String aheadText = s.getString("prepare-ahead", "").trim();
        if (!aheadText.isEmpty()) {
            try {
                ahead = Durations.parse(aheadText);
            } catch (IllegalArgumentException e) {
                problems.add(at + "prepare-ahead: off, " + e.getMessage());
            }
            if (ahead > 0 && !pregenerate) {
                problems.add(at + "prepare-ahead: off, it needs pregenerate: true");
                ahead = 0;
            }
        }
        String name = s.getString("name", "").trim();
        return new WorldSet(id, name.isEmpty() ? id : name, schedule, text,
                Collections.unmodifiableMap(radius), List.copyOf(seeds),
                pregenerate, s.getBoolean("border", true), ahead);
    }

    private static int radius(ConfigurationSection s, String at, String key, int fallback, List<String> problems) {
        int r = s.getInt(key, fallback);
        if (r < 64 || r > MAX_RADIUS) {
            problems.add(at + key + " must be 64-" + MAX_RADIUS + ", got " + r);
            return Math.clamp(r, 64, MAX_RADIUS);
        }
        return r;
    }

    private static List<Long> warnings(ConfigurationSection c, List<String> problems) {
        List<Long> all = new ArrayList<>();
        for (String raw : c.isList("warnings") ? c.getStringList("warnings") : List.of("1d", "1h", "10m", "1m")) {
            try {
                all.add(Durations.parse(raw));
            } catch (IllegalArgumentException e) {
                problems.add("warnings: " + e.getMessage());
            }
        }
        return all.stream().filter(s -> s > 0).distinct().sorted(Collections.reverseOrder()).toList();
    }

    private static Discord discord(ConfigurationSection c, List<String> problems) {
        String url = c.getString("discord.webhook", "").trim();
        if (!url.isEmpty() && !WEBHOOK.matcher(url).matches()) {
            // The address is as good as a password, so it is not repeated here.
            problems.add("discord.webhook: not the address of a Discord webhook, nothing is sent");
            url = "";
        }
        String mention = c.getString("discord.mention", "").trim();
        if (!MENTION.matcher(mention).matches()) {
            problems.add("discord.mention must be @everyone, @here, <@&role id> or empty");
            mention = "";
        }
        return new Discord(url, c.getString("discord.language", "en").trim().toLowerCase(Locale.ROOT), mention,
                c.getBoolean("discord.progress", true));
    }

    private static List<String> commands(ConfigurationSection c, String key) {
        return c.getStringList(key).stream().map(String::trim).map(s -> s.startsWith("/") ? s.substring(1) : s)
                .filter(s -> !s.isEmpty()).toList();
    }

    private static With with(ConfigurationSection c, String key, List<String> problems) {
        return With.valueOf(choice(c, key, List.of("auto", "chunky", "server"), problems).toUpperCase(Locale.ROOT));
    }

    /** The first of {@code allowed} is what counts when nothing or something else is given. */
    private static String choice(ConfigurationSection c, String key, List<String> allowed, List<String> problems) {
        String v = c.getString(key, allowed.getFirst()).trim().toLowerCase(Locale.ROOT);
        if (!allowed.contains(v)) {
            problems.add(key + " must be one of " + String.join(", ", allowed) + ", got " + v);
            return allowed.getFirst();
        }
        return v;
    }
}
