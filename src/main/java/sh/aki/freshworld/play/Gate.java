package sh.aki.freshworld.play;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.reset.Resets.Running;
import sh.aki.freshworld.world.Dim;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Who is let into the worlds, and where players go when a world they were in is no more. */
public final class Gate implements Listener {

    public static final String BYPASS = "freshworld.bypass";

    private final FreshWorldPlugin plugin;
    /** The set and its season a player is in, to tell after a reset that the world of then is gone. */
    private final NamespacedKey visit;
    /** Where the player was before going in. */
    private final NamespacedKey back;
    private final Map<UUID, BukkitTask> waiting = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    /** For the threads that logins come on. */
    private volatile boolean closed;
    private volatile Component closedText = Component.empty();
    private volatile Set<UUID> operators = Set.of();

    public Gate(FreshWorldPlugin plugin) {
        this.plugin = plugin;
        this.visit = new NamespacedKey(plugin, "visit");
        this.back = new NamespacedKey(plugin, "back");
    }

    /** The set that everyone who joins is sent to, if the server is only for that. */
    private Optional<Running> joinSet() {
        return plugin.settings().entry().onJoin() ? plugin.resets().all().stream().findFirst() : Optional.empty();
    }

    /** Called every second. */
    public void tick() {
        PluginConfig.Entry entry = plugin.settings().entry();
        Optional<Running> set = joinSet().filter(r -> !r.open());
        if (set.isPresent()) {
            Running r = set.get();
            String lang = plugin.messages().languageOf(Bukkit.getConsoleSender());
            closedText = plugin.messages().in(lang, "gate.closed", r.set().name(), r.percent());
        }
        closed = set.isPresent() && entry.kick();
        operators = Bukkit.getOperators().stream().map(OfflinePlayer::getUniqueId).collect(Collectors.toUnmodifiableSet());
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (set.isPresent() && !entry.kick()) {
                Component text = plugin.messages().get(p, "gate.bar", set.get().set().name(), set.get().percent());
                BossBar bar = bars.computeIfAbsent(p.getUniqueId(), u -> {
                    BossBar b = BossBar.bossBar(text, 0, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
                    p.showBossBar(b);
                    return b;
                });
                bar.name(text).progress(set.get().percent() / 100f);
            } else {
                hideBar(p);
            }
        }
    }

    private void hideBar(Player p) {
        BossBar bar = bars.remove(p.getUniqueId());
        if (bar != null) {
            p.hideBossBar(bar);
        }
    }

    // ---- in and out

    /** {@code /resource}: moves the player in after a moment of standing still. */
    public void enter(Player p, Running r) {
        if (!r.open() && !p.hasPermission(BYPASS) || r.main() == null) {
            tellClosed(p, r);
            return;
        }
        after(p, "go.wait", () -> go(p, r, plugin.settings().entry().random()));
    }

    /** Back to where the player came from. */
    public void leave(Player p) {
        after(p, "go.wait-back", () -> p.teleportAsync(before(p)));
    }

    private void after(Player p, String message, Runnable then) {
        BukkitTask old = waiting.remove(p.getUniqueId());
        if (old != null) {
            old.cancel();
        }
        int seconds = plugin.settings().entry().waitSeconds();
        if (seconds == 0 || p.hasPermission(BYPASS)) {
            then.run();
            return;
        }
        plugin.messages().send(p, message, seconds);
        Location start = p.getLocation();
        double health = p.getHealth();
        int[] left = {seconds * 4};
        waiting.put(p.getUniqueId(), Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            boolean moved = !p.isOnline() || p.isDead() || !p.getWorld().equals(start.getWorld())
                    || p.getLocation().distanceSquared(start) > 0.25 || p.getHealth() < health;
            if (moved || --left[0] <= 0) {
                BukkitTask t = waiting.remove(p.getUniqueId());
                if (t != null) {
                    t.cancel();
                }
                if (!moved) {
                    then.run();
                } else if (p.isOnline()) {
                    plugin.messages().send(p, "go.cancelled");
                }
            }
        }, 5L, 5L));
    }

    private void go(Player p, Running r, boolean random) {
        World w = r.main();
        if (w == null) {
            return;
        }
        Dim dim = r.state().dims.iterator().next();
        int radius = r.set().radius().getOrDefault(dim, 64);
        CompletableFuture<Location> place = random ? Landing.random(w, radius)
                : CompletableFuture.completedFuture(w.getSpawnLocation().add(0.5, 0, 0.5));
        place.thenAccept(at -> {
            if (!p.isOnline() || !(r.open() || p.hasPermission(BYPASS))) {
                return;
            }
            Location from = p.getLocation();
            if (plugin.resets().of(from.getWorld()).isEmpty()) {
                p.getPersistentDataContainer().set(back, PersistentDataType.STRING, write(from));
            }
            p.teleportAsync(at).thenAccept(ok -> {
                if (ok) {
                    String key = r.state().next == 0 ? "go.done" : "go.done-until";
                    plugin.messages().send(p, key, r.set().name(), plugin.date(r.state().next));
                }
            });
        });
    }

    private void tellClosed(Player p, Running r) {
        plugin.messages().send(p, switch (r.state().phase) {
            case NEW -> "go.new";
            case GENERATING -> "go.generating";
            default -> "go.closed";
        }, r.set().name(), r.percent());
    }

    /** Out of a world that is about to be deleted. */
    public void sendAway(Player p) {
        PluginConfig.Entry entry = plugin.settings().entry();
        if (entry.onJoin() && entry.kick() && !p.hasPermission(BYPASS)) {
            p.kick(plugin.messages().get(p, "gate.kicked"));
            return;
        }
        if (p.isDead()) {
            p.spigot().respawn();
        }
        p.leaveVehicle();
        p.eject();
        p.teleport(before(p));
    }

    /** With a set that everyone plays in: all who waited go there. */
    public void opened(Running r) {
        if (joinSet().filter(j -> j == r).isPresent()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (plugin.resets().of(p.getWorld()).isEmpty()) {
                    go(p, r, plugin.settings().entry().random());
                }
            }
        }
    }

    private Location before(Player p) {
        Location at = read(p.getPersistentDataContainer().get(back, PersistentDataType.STRING));
        return at == null || plugin.resets().of(at.getWorld()).isPresent() ? home() : at;
    }

    private static Location home() {
        return Bukkit.getWorlds().getFirst().getSpawnLocation().add(0.5, 0, 0.5);
    }

    private static String write(Location l) {
        return l.getWorld().getUID() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    private static Location read(String s) {
        String[] p = s == null ? new String[0] : s.split(";");
        if (p.length != 6) {
            return null;
        }
        World w = Bukkit.getWorld(UUID.fromString(p[0]));
        return w == null ? null : new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                Float.parseFloat(p[4]), Float.parseFloat(p[5]));
    }

    // ---- events

    @EventHandler
    public void onLogin(AsyncPlayerPreLoginEvent e) {
        if (closed && e.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED && !operators.contains(e.getUniqueId())) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, closedText);
        }
    }

    @EventHandler
    public void onPing(ServerListPingEvent e) {
        if (joinSet().filter(r -> !r.open()).isPresent()) {
            e.motd(closedText);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Optional<Running> here = plugin.resets().of(p.getWorld());
        String was = p.getPersistentDataContainer().get(visit, PersistentDataType.STRING);
        // The world of then is gone: the same place in the next one may be inside a mountain.
        boolean stale = was != null ? here.map(r -> !was.equals(season(r))).orElse(true) : here.isPresent();
        if (stale || here.isPresent() && !here.get().open() && !p.hasPermission(BYPASS)) {
            p.teleport(before(p));
        }
        remember(p);
        Optional<Running> join = joinSet();
        if (join.isPresent() && plugin.resets().of(p.getWorld()).isEmpty()) {
            if (join.get().open()) {
                go(p, join.get(), plugin.settings().entry().random());
            } else {
                tellClosed(p, join.get());
            }
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        remember(e.getPlayer());
    }

    private void remember(Player p) {
        PersistentDataContainer data = p.getPersistentDataContainer();
        plugin.resets().of(p.getWorld()).ifPresentOrElse(r -> data.set(visit, PersistentDataType.STRING, season(r)),
                () -> data.remove(visit));
    }

    private static String season(Running r) {
        return r.state().id + ":" + r.state().key + ":" + r.state().season;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        bars.remove(e.getPlayer().getUniqueId());
        BukkitTask t = waiting.remove(e.getPlayer().getUniqueId());
        if (t != null) {
            t.cancel();
        }
    }

    /** No other way in while the worlds are not ready, such as another plugin's warps. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo().getWorld().equals(e.getFrom().getWorld()) || e.getPlayer().hasPermission(BYPASS)) {
            return;
        }
        plugin.resets().of(e.getTo().getWorld()).filter(r -> !r.open()).ifPresent(r -> {
            e.setCancelled(true);
            tellClosed(e.getPlayer(), r);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        if (e.getRespawnReason() == PlayerRespawnEvent.RespawnReason.END_PORTAL) {
            // The game lets players leave the End by respawning, which is in the main world for it.
            Optional<World> normal = plugin.resets().of(e.getPlayer().getWorld()).filter(Running::open).map(r -> r.world(Dim.NORMAL));
            if (normal.isPresent()) {
                e.setRespawnLocation(normal.get().getSpawnLocation().add(0.5, 0, 0.5));
                return;
            }
        }
        Optional<Running> to = plugin.resets().of(e.getRespawnLocation().getWorld());
        if (to.isPresent() && !to.get().open()) {
            e.setRespawnLocation(home());
        } else if (to.isEmpty() && !e.isBedSpawn() && !e.isAnchorSpawn()) {
            joinSet().filter(Running::open).map(Running::main)
                    .ifPresent(w -> e.setRespawnLocation(w.getSpawnLocation().add(0.5, 0, 0.5)));
        }
    }

    public void close() {
        Bukkit.getOnlinePlayers().forEach(this::hideBar);
    }
}
