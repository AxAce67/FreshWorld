package sh.aki.freshworld.world;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What must never be deleted, and what must be. */
class WorldFilesTest {

    @TempDir
    Path dir;
    private Path world;

    @BeforeEach
    void aWorldOfThePlayers() throws IOException {
        world = Files.createDirectories(dir.resolve("survival"));
        Files.createDirectories(world.resolve("region"));
        Files.writeString(world.resolve("region/r.0.0.mca"), "homes");
    }

    private Path made(String name, String key) throws IOException {
        Path f = dir.resolve(name);
        WorldFiles.mark(f, key);
        Files.createDirectories(f.resolve("region"));
        Files.writeString(f.resolve("region/r.0.0.mca"), "ores");
        return f;
    }

    @Test
    void aWorldWithoutTheMarkStays() {
        assertThrows(IOException.class, () -> WorldFiles.delete(world, "k", List.of()));
        assertThrows(IOException.class, () -> WorldFiles.mark(world, "k"));
        assertFalse(WorldFiles.free(world, "k"));
        assertTrue(Files.exists(world.resolve("region/r.0.0.mca")));
        assertFalse(Files.exists(world.resolve(WorldFiles.MARK)));
    }

    @Test
    void theMarkOfAnotherSetIsNotEnough() throws IOException {
        Path f = made("resource", "one");
        assertThrows(IOException.class, () -> WorldFiles.delete(f, "two", List.of()));
        assertTrue(Files.exists(f.resolve("region/r.0.0.mca")));
    }

    @Test
    void whatItMadeGoesCompletely() throws IOException {
        Path f = made("resource", "k");
        WorldFiles.delete(f, "k", List.of(world));
        assertFalse(Files.exists(f));
        assertTrue(Files.exists(world.resolve("region/r.0.0.mca")));
        WorldFiles.delete(f, "k", List.of()); // a second time after a crash
    }

    @Test
    void onlyItsOwnWorldsGetAnotherName() throws IOException {
        Path f = made("resource_next", "k");
        Path to = dir.resolve("resource");
        assertThrows(IOException.class, () -> WorldFiles.rename(f, world, "k"));
        assertThrows(IOException.class, () -> WorldFiles.rename(world, to, "k"));
        WorldFiles.rename(f, to, "k");
        assertTrue(WorldFiles.marked(to, "k") && Files.exists(to.resolve("region/r.0.0.mca")) && !Files.exists(f));
        WorldFiles.rename(f, to, "k"); // a second time after a crash
        assertEquals("homes", Files.readString(world.resolve("region/r.0.0.mca")));
    }

    @Test
    void aLoadedWorldStays() throws IOException {
        Path f = made("resource", "k");
        Path inside = Files.createDirectories(f.resolve("inner"));
        assertThrows(IOException.class, () -> WorldFiles.delete(f, "k", List.of(f)));
        assertThrows(IOException.class, () -> WorldFiles.delete(f, "k", List.of(inside)));
        assertTrue(Files.exists(f.resolve("region/r.0.0.mca")));
    }

    @Test
    void linksAreNotFollowed() throws IOException {
        Path f = made("resource", "k");
        Files.createSymbolicLink(f.resolve("link"), world);
        Path linked = Files.createSymbolicLink(dir.resolve("linked"), f);
        assertThrows(IOException.class, () -> WorldFiles.delete(linked, "k", List.of()));
        WorldFiles.delete(f, "k", List.of());
        assertTrue(Files.exists(world.resolve("region/r.0.0.mca")));
    }

    @Test
    void knowsBothPlacesOfWorlds() {
        assertEquals(dir.resolve("resource"), WorldFiles.folder(dir, dir.resolve("world"), "resource"));
        assertEquals(dir.resolve("world/dimensions/minecraft/resource"),
                WorldFiles.folder(dir, dir.resolve("world/dimensions/minecraft/overworld"), "resource"));
    }
}
