package sh.aki.freshworld.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleTest {

    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

    /** 2026-12-27 is a Sunday. */
    @ParameterizedTest
    @CsvSource({
            "every monday 04:00,    2026-12-27T10:00, 2026-12-28T04:00",
            "every mon 4:00,        2026-12-28T03:59, 2026-12-28T04:00",
            "Every  Monday 04:00,   2026-12-28T04:00, 2027-01-04T04:00",
            "weekly sunday 04:00,   2026-12-27T10:00, 2027-01-03T04:00",
            "every 30 days 04:00,   2026-12-27T10:00, 2027-01-26T04:00",
            "every day 04:00,       2026-12-27T03:00, 2026-12-28T04:00",
            "every 2 weeks 04:00,   2026-12-27T10:00, 2027-01-10T04:00",
            "every 12 hours,        2026-12-27T10:30, 2026-12-27T22:30",
            "every hour,            2026-12-27T10:30, 2026-12-27T11:30",
            "monthly 1 04:00,       2026-12-27T10:00, 2027-01-01T04:00",
            "monthly 31 04:00,      2027-01-31T05:00, 2027-02-28T04:00",
    })
    void nextTime(String text, String from, String expected) {
        Instant next = Schedule.parse(text).next(LocalDateTime.parse(from).atZone(TOKYO).toInstant(), TOKYO).orElseThrow();
        assertEquals(LocalDateTime.parse(expected), LocalDateTime.ofInstant(next, TOKYO));
    }

    @Test
    void neverHasNoNext() {
        assertTrue(Schedule.parse("never").next(Instant.now(), TOKYO).isEmpty());
    }

    /** 04:00 stays 04:00 when the clocks change in between. */
    @Test
    void keepsTheHourAcrossSummerTime() {
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        Instant next = Schedule.parse("every monday 04:00")
                .next(LocalDateTime.parse("2027-03-27T12:00").atZone(berlin).toInstant(), berlin).orElseThrow();
        assertEquals(LocalDateTime.parse("2027-03-29T04:00"), LocalDateTime.ofInstant(next, berlin));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "monday", "every monday", "every monday 25:00", "every 0 days 04:00", "every 30 days",
            "monthly 32 04:00", "monthly 0 04:00", "every blursday 04:00", "every 0 hours", "daily"})
    void refusesWhatItDoesNotKnow(String text) {
        assertThrows(IllegalArgumentException.class, () -> Schedule.parse(text));
    }

    @org.junit.jupiter.api.Test
    void zoneShiftKeepsSkippedWeekAndLegacyInstant() {
        var s = Schedule.parse("every monday 04:00");
        var tokyo = java.time.ZoneId.of("Asia/Tokyo");
        var now = java.time.Instant.parse("2027-01-01T00:00:00Z");
        long old = java.time.Instant.parse("2027-01-11T04:00:00Z").toEpochMilli();
        org.junit.jupiter.api.Assertions.assertEquals(old, s.inZone(old, "", tokyo, now));
        org.junit.jupiter.api.Assertions.assertEquals(java.time.Instant.parse("2027-01-10T19:00:00Z").toEpochMilli(),
                s.inZone(old, "UTC", tokyo, now));
    }
}
