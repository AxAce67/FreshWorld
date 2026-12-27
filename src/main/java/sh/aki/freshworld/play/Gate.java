package sh.aki.freshworld.play;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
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
import sh.aki.freshworld.FreshWorldPlugin;
import sh.aki.freshworld.config.PluginConfig;
import sh.aki.freshworld.reset.Running;
import sh.aki.freshworld.world.Dim;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lets players into the worlds only when they are ready, and moves those out whose world is no more. */
public final class Gate implements Listener {

    public static final String BYPASS = "freshworld.bypass";

    private final FreshWorldPlugin plugin;
    /** The set and its season a player is in, to tell after a reset that the world of then is gone. */
    private final NamespacedKey visit;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    /** For the threads that logins come on. */
    private volatile boolean closed;
    private volatile Component closedText = Component.empty();
    private volatile Set<UUID> operators = Set.of();

    public Gate(FreshWorldPlugin plugin) {
        this.plugin = plugin;
        this.visit = new NamespacedKey(plugin, "visit");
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

    void tellClosed(Player p, Running r) {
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
        p.teleport(plugin.trips().before(p));
    }

    /** With a set that everyone plays in: all who waited go there. */
    public void opened(Running r) {
        if (joinSet().filter(j -> j == r).isPresent()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (plugin.resets().of(p.getWorld()).isEmpty()) {
                    plugin.trips().go(p, r);
                }
            }
        }
    }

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
            p.teleport(plugin.trips().before(p));
        }
        remember(p);
        Optional<Running> join = joinSet();
        if (join.isPresent() && plugin.resets().of(p.getWorld()).isEmpty()) {
            if (join.get().open()) {
                plugin.trips().go(p, join.get());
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
        plugin.trips().quit(e.getPlayer());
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
            Optional<World> normal = plugin.resets().of(e.getPlayer().getWorld())
                    .filter(Running::open).map(r -> r.world(Dim.NORMAL));
            if (normal.isPresent()) {
                e.setRespawnLocation(Landing.onSpawn(normal.get()));
                return;
            }
        }
        Optional<Running> to = plugin.resets().of(e.getRespawnLocation().getWorld());
        if (to.isPresent() && !to.get().open()) {
            e.setRespawnLocation(Trips.home());
        } else if (to.isEmpty() && !e.isBedSpawn() && !e.isAnchorSpawn()) {
            joinSet().filter(Running::open).map(Running::main)
                    .ifPresent(w -> e.setRespawnLocation(Landing.onSpawn(w)));
        }
    }

    public void close() {
        Bukkit.getOnlinePlayers().forEach(this::hideBar);
    }
}
