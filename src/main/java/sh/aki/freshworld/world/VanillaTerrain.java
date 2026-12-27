package sh.aki.freshworld.world;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

/**
 * The game's own terrain in every way. All it adds is a spawn: the server would otherwise look for one while making the
 * world, and stand still for up to ten seconds.
 */
final class VanillaTerrain extends ChunkGenerator {

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return world.getEnvironment() == World.Environment.THE_END ? new Location(world, 100.5, 50, 0.5)
                : new Location(world, 0.5, 80, 0.5);
    }

    @Override
    public boolean shouldGenerateNoise() {
        return true;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return true;
    }

    @Override
    public boolean shouldGenerateCaves() {
        return true;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return true;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return true;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return true;
    }
}
