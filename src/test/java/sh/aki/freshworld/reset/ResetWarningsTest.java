package sh.aki.freshworld.reset;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResetWarningsTest {
    @Test
    void skipMissedWarningsOnRestartButReportLaterDelaysOnlyOnce() {
        var w = new ResetWarnings();
        var times = java.util.List.of(60L, 30L, 10L);
        assertTrue(w.poll(45000, times).isEmpty());
        assertEquals(24, w.poll(24400, times).orElseThrow());
        assertTrue(w.poll(23000, times).isEmpty());
        assertEquals(10, w.poll(9100, times).orElseThrow());
        w.reset();
        assertEquals(60, w.poll(59500, times).orElseThrow());
    }
}
