package sh.aki.freshworld.reset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sh.aki.freshworld.world.Dim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetStateTest {

    @TempDir
    Path dir;

    @Test
    void comesBackAsItWas() throws IOException {
        SetState s = new SetState("resource");
        s.phase = SetState.Phase.GENERATING;
        s.season = 3;
        s.now = new Batch("resource", Long.MIN_VALUE + 7, Map.of(Dim.NORMAL, 2000, Dim.THE_END, 500));
        s.ahead = new Batch("resource_next", 12, Map.of(Dim.NETHER, 300));
        s.ahead.chunks = 5;
        s.aheadReady = true;
        s.next = 1_800_000_000_123L;
        s.zone = "Asia/Tokyo";
        s.schedule = "every monday 04:00";
        s.now.generated.add(Dim.NORMAL);
        s.chunkyBorder = true;
        s.message = "1234567890123456789";
        s.messageKey = "discord.closing";
        s.now.chunks = 99;
        s.rules.put(Dim.NORMAL, Map.of("keepInventory", "true", "minecraft:spawn.mobs", "false"));
        Path f = dir.resolve("data/resource.yml");
        s.save(f);
        SetState b = SetState.load("resource", f);
        assertEquals(s.key, b.key);
        assertEquals(s.phase, b.phase);
        assertEquals(3, b.season);
        assertSame(s.now, b.now);
        assertSame(s.ahead, b.ahead);
        assertTrue(b.aheadReady);
        assertEquals(s.next, b.next);
        assertEquals(s.schedule, b.schedule);
        assertEquals(s.zone, b.zone);
        assertEquals(s.chunkyBorder, b.chunkyBorder);
        assertEquals(s.message, b.message);
        assertEquals(s.messageKey, b.messageKey);
        assertEquals(s.rules, b.rules);
    }

    private static void assertSame(Batch a, Batch b) {
        assertEquals(a.name, b.name);
        assertEquals(a.seed, b.seed);
        assertEquals(a.radius, b.radius);
        assertEquals(a.generated, b.generated);
        assertEquals(a.chunks, b.chunks);
    }

    /** Version 0.1.0 wrote which worlds there are, but not how far they go. */
    @Test
    void readsTheFilesOf010() throws IOException {
        Path f = dir.resolve("old.yml");
        Files.writeString(f, "key: 6f1e11de-8e85-4b7d-89bb-f9f23f456ed5\nphase: OPEN\nseason: 2\nseed: 7\nworlds: [NORMAL, NETHER]\n");
        SetState s = SetState.load("old", f);
        assertEquals(7, s.now.seed);
        assertEquals(Map.of(Dim.NORMAL, 0, Dim.NETHER, 0), s.now.radius);
        assertNull(s.ahead);
    }

    /** Without its key the worlds could not be told from others, so a damaged file is not taken for a new one. */
    @Test
    void aDamagedFileIsAnError() throws IOException {
        Path f = dir.resolve("a.yml");
        for (String text : new String[]{"", "phase: OPEN", "key: x\nphase: OPEN", "{{{"}) {
            Files.writeString(f, text);
            assertThrows(IOException.class, () -> SetState.load("a", f), text);
        }
    }

    @Test
    void failedWriteDoesNotPublishTransitionsOrSkip() throws IOException {
        Path f = dir.resolve("state.yml");
        SetState s = new SetState("resource");
        s.phase = SetState.Phase.OPEN;
        s.next = 123;
        s.save(f);
        Path blocker = Files.createDirectory(dir.resolve("state.yml.tmp"));
        for (var phase : SetState.Phase.values()) {
            assertThrows(IOException.class, () -> s.commit(f, draft -> {
                draft.next = 456;
                draft.phase = phase;
                draft.season++;
            }));
            assertEquals(SetState.Phase.OPEN, s.phase);
            assertEquals(0, s.season);
            assertEquals(123, s.next);
            assertEquals(123, SetState.load(s.id, f).next);
        }
        Files.delete(blocker);
        s.commit(f, draft -> draft.phase = SetState.Phase.CLEARING);
        assertEquals(SetState.Phase.CLEARING, SetState.load(s.id, f).phase);
        assertEquals(SetState.Phase.CLEARING, s.phase);
    }
}
