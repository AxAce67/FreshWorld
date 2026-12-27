package sh.aki.freshworld.reset;

import org.bukkit.Bukkit;
import org.bukkit.World;
import sh.aki.freshworld.config.PluginConfig.WorldSet;
import sh.aki.freshworld.reset.SetState.Phase;
import sh.aki.freshworld.world.Dim;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A set with what is known about it only while the server runs. */
public final class Running {
    WorldSet set;
    final SetState state;
    double percent;
    Dim generating;
    /** The last warning given, in seconds before the reset. */
    long warned = Long.MAX_VALUE;
    /** Something runs that calls back when it is done. */
    boolean busy;
    int failures;
    long retryAt;
    String problem;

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

    /** Of all its worlds together, 0 to 100. */
    public int percent() {
        if (state.phase != Phase.GENERATING) {
            return 0;
        }
        double total = 0;
        double done = 0;
        for (Map.Entry<Dim, Integer> e : state.radius.entrySet()) {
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
