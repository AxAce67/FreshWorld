package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import sh.aki.freshworld.config.PluginConfig.WorldSet;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Dim;

import java.util.List;

/** A set with what is known about it only while the server runs. */
public final class Running {
    WorldSet set;
    final SetState state;
    /** The last warning given, in seconds before the reset. */
    long warned = Long.MAX_VALUE;
    /** Something runs that calls back when it is done. */
    boolean busy;
    int failures;
    long retryAt;
    String problem;
    /** What the admins were told of a reset that could not begin. */
    String told;
    /** Bytes that a reset would need and that there are, when it is not enough. */
    long needed;
    long free;
    long aheadRetryAt;

    Running(WorldSet set, SetState state) {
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

    /** How much of the worlds is generated. */
    public int percent() {
        return state.phase == Phase.GENERATING ? state.now.percent() : 0;
    }

    public String problem() {
        return problem;
    }

    /** The same for the next worlds: -1 when there are none, 100 when they are ready. */
    public int aheadPercent() {
        return state.ahead == null ? -1 : state.aheadReady ? 100 : state.ahead.percent();
    }

    public long needed() {
        return needed;
    }

    public long free() {
        return free;
    }

    public World world(Dim d) {
        return state.now.world(d);
    }

    public List<World> worlds() {
        return state.now.worlds();
    }

    /** Where players arrive: the overworld if there is one. */
    public World main() {
        return worlds().isEmpty() ? null : worlds().getFirst();
    }
}
