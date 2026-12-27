package sh.aki.freshworld.world;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceTest {

    @Test
    void isCloseToWhatTheDefaultSizesTook() {
        long mb = Space.needed(Map.of(Dim.NORMAL, 2000, Dim.NETHER, 1000, Dim.THE_END, 1000)) / 1_000_000;
        assertTrue(mb > 900 && mb < 1500, mb + " MB");
    }

    @Test
    void addsUpFolders(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("a/b"));
        Files.write(dir.resolve("a/b/c"), new byte[5000]);
        assertTrue(Space.size(List.of(dir.resolve("a"), dir.resolve("missing"))) >= 5000);
        assertEquals(0, Space.size(List.of(dir.resolve("missing"))));
    }
}
