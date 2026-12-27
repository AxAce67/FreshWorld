package sh.aki.freshworld.generate;

import org.bukkit.World;

import java.util.function.DoubleConsumer;

/** Generates a square around 0, 0 of one world at a time. The callbacks come on the server's thread. */
public interface Generator {

    /**
     * @param fresh    false to go on with what a restart interrupted
     * @param progress 0 to 100
     */
    void start(World world, int radius, boolean fresh, DoubleConsumer progress, Runnable done);

    /** Leaves the world as it is, for good when {@code forget} is set. */
    void stop(boolean forget);
}
