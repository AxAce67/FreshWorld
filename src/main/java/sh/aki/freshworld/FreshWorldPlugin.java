package sh.aki.freshworld;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import sh.aki.freshworld.bstats.Metrics;
import sh.aki.freshworld.command.FreshWorldCommand;
import sh.aki.freshworld.command.ResourceCommand;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.generate.Borders;
import sh.aki.freshworld.i18n.Messages;
import sh.aki.freshworld.notify.Announcer;
import sh.aki.freshworld.notify.Discord;
import sh.aki.freshworld.play.Gate;
import sh.aki.freshworld.play.Portals;
import sh.aki.freshworld.play.Trips;
import sh.aki.freshworld.reset.Resets;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/** Worlds for gathering resources that are deleted and made again on a schedule. */
public final class FreshWorldPlugin extends JavaPlugin {

    public static final String ADMIN = "freshworld.admin";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private volatile PluginConfig settings;
    private volatile Messages messages;
    private Resets resets;
    private Gate gate;
    private Trips trips;
    private Discord discord;
    private Announcer announcer;

    @Override
    public void onEnable() {
        if (!load()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        discord = new Discord(this);
        announcer = new Announcer(this, discord);
        gate = new Gate(this);
        trips = new Trips(this);
        resets = new Resets(this);
        resets.sync();
        getServer().getPluginManager().registerEvents(gate, this);
        getServer().getPluginManager().registerEvents(new Portals(this), this);
        getServer().getPluginManager().registerEvents(new Updates(this), this);
        new Metrics(this, 36315);
        command("freshworld", new FreshWorldCommand(this));
        command("resource", new ResourceCommand(this));
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            Placeholders.add(this);
        }
        // Once before the first player can join.
        gate.tick();
        getServer().getScheduler().runTaskTimer(this, () -> {
            resets.tick();
            gate.tick();
            discord.tick();
        }, 20L, 20L);
        // Plugins that this one works with may start after it.
        getServer().getScheduler().runTask(this, this::checkPlugins);
    }

    private void command(String name, TabExecutor executor) {
        PluginCommand c = Objects.requireNonNull(getCommand(name));
        c.setExecutor(executor);
        c.setTabCompleter(executor);
    }

    @Override
    public void onDisable() {
        if (resets != null) {
            resets.close();
            gate.close();
        }
    }

    private void checkPlugins() {
        if (settings.generateWith() == PluginConfig.With.CHUNKY && !Bukkit.getPluginManager().isPluginEnabled("Chunky")) {
            getLogger().warning("config.yml: pregenerate-with is chunky, but Chunky is not running");
        }
        if (Borders.missing(settings.borderWith())) {
            getLogger().warning("config.yml: border-with is chunky, but ChunkyBorder is not running; "
                    + "the game's own border is used");
        }
    }

    /** Reloads config and messages. On failure the previous state is kept. */
    private boolean load() {
        try {
            saveDefaultConfig();
            // reloadConfig would take a file with a mistake in it for an empty one.
            new YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
            reloadConfig();
            PluginConfig parsed = PluginConfig.parse(getConfig());
            Messages loaded = Messages.load(parsed.language(), getDataFolder().toPath().resolve("lang"));
            parsed.problems().forEach(w -> getLogger().warning("config.yml: " + w));
            settings = parsed;
            messages = loaded;
            return true;
        } catch (InvalidConfigurationException e) {
            getLogger().warning("Not loaded, config.yml has a mistake: " + e.getMessage());
            return false;
        } catch (IOException | RuntimeException e) {
            getLogger().severe("Could not load the configuration: " + e);
            return false;
        }
    }

    /** False if the settings could not be read; the ones before stay. */
    public boolean reload() {
        if (!load()) {
            return false;
        }
        resets.sync();
        checkPlugins();
        return true;
    }

    /** A point in time as the config's time zone has it. */
    public String date(long millis) {
        return millis == 0 ? "-" : DATE.format(Instant.ofEpochMilli(millis).atZone(settings.zone()));
    }

    @SuppressWarnings("deprecation") // the other way to read the version is experimental in the oldest supported API
    public String version() {
        return getDescription().getVersion();
    }

    public PluginConfig settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public Resets resets() {
        return resets;
    }

    public Gate gate() {
        return gate;
    }

    public Trips trips() {
        return trips;
    }

    public Discord discord() {
        return discord;
    }

    public Announcer announcer() {
        return announcer;
    }
}
