package sh.aki.freshworld.config;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a world is reset: {@code every monday 04:00}, {@code every 30 days 04:00}, {@code every 2 weeks 04:00},
 * {@code every 12 hours}, {@code monthly 1 04:00} or {@code never}.
 */
public sealed interface Schedule {

    /** The first time after {@code from}, or empty for never. */
    Optional<Instant> next(Instant from, ZoneId zone);

    /** Preserve the planned calendar date, even for skipped occurrences. */
    default long inZone(long nextMillis, String previous, ZoneId zone, Instant now) {
        if (nextMillis == 0 || previous.isEmpty() || this instanceof Hours || this instanceof Never) return nextMillis;
        LocalDate date = Instant.ofEpochMilli(nextMillis).atZone(ZoneId.of(previous)).toLocalDate();
        LocalTime clock = this instanceof Weekly w ? w.time() : this instanceof Days d ? d.time() : ((Monthly) this).time();
        Instant shifted = date.atTime(clock).atZone(zone).toInstant();
        return (shifted.isAfter(now) ? shifted : next(now, zone).orElseThrow()).toEpochMilli();
    }

    record Never() implements Schedule {
        @Override
        public Optional<Instant> next(Instant from, ZoneId zone) {
            return Optional.empty();
        }
    }

    record Weekly(DayOfWeek day, LocalTime time) implements Schedule {
        @Override
        public Optional<Instant> next(Instant from, ZoneId zone) {
            LocalDate date = from.atZone(zone).toLocalDate();
            date = date.plusDays((day.getValue() - date.getDayOfWeek().getValue() + 7) % 7);
            ZonedDateTime at = date.atTime(time).atZone(zone);
            return Optional.of((at.toInstant().isAfter(from) ? at : date.plusWeeks(1).atTime(time).atZone(zone)).toInstant());
        }
    }

    record Days(int days, LocalTime time) implements Schedule {
        @Override
        public Optional<Instant> next(Instant from, ZoneId zone) {
            return Optional.of(from.atZone(zone).toLocalDate().plusDays(days).atTime(time).atZone(zone).toInstant());
        }
    }

    record Hours(int hours) implements Schedule {
        @Override
        public Optional<Instant> next(Instant from, ZoneId zone) {
            return Optional.of(from.plusSeconds(hours * 3600L));
        }
    }

    /** In a month that is too short, the last day of it. */
    record Monthly(int day, LocalTime time) implements Schedule {
        @Override
        public Optional<Instant> next(Instant from, ZoneId zone) {
            YearMonth month = YearMonth.from(from.atZone(zone));
            Instant at = in(month, zone);
            return Optional.of(at.isAfter(from) ? at : in(month.plusMonths(1), zone));
        }

        private Instant in(YearMonth month, ZoneId zone) {
            return month.atDay(Math.min(day, month.lengthOfMonth())).atTime(time).atZone(zone).toInstant();
        }
    }

    Pattern WEEKLY = Pattern.compile("(?:every|weekly) ([a-z]+) (\\d{1,2}:\\d{2})");
    Pattern DAYS = Pattern.compile("every (?:(\\d{1,4}) )?(day|week)s? (\\d{1,2}:\\d{2})");
    Pattern HOURS = Pattern.compile("every (?:(\\d{1,5}) )?hours?");
    Pattern MONTHLY = Pattern.compile("monthly (\\d{1,2}) (\\d{1,2}:\\d{2})");

    /** @throws IllegalArgumentException when it is none of the forms above */
    static Schedule parse(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (s.equals("never")) {
            return new Never();
        }
        Matcher m = DAYS.matcher(s);
        if (m.matches()) {
            return new Days(count(m.group(1), raw) * (m.group(2).equals("week") ? 7 : 1), time(m.group(3), raw));
        }
        m = HOURS.matcher(s);
        if (m.matches()) {
            return new Hours(count(m.group(1), raw));
        }
        m = MONTHLY.matcher(s);
        if (m.matches()) {
            int day = Integer.parseInt(m.group(1));
            if (day < 1 || day > 31) {
                throw bad(raw);
            }
            return new Monthly(day, time(m.group(2), raw));
        }
        m = WEEKLY.matcher(s);
        if (m.matches()) {
            for (DayOfWeek d : DayOfWeek.values()) {
                String name = d.name().toLowerCase(Locale.ROOT);
                if (name.equals(m.group(1)) || name.substring(0, 3).equals(m.group(1))) {
                    return new Weekly(d, time(m.group(2), raw));
                }
            }
        }
        throw bad(raw);
    }

    private static int count(String number, String raw) {
        int n = number == null ? 1 : Integer.parseInt(number);
        if (n < 1) {
            throw bad(raw);
        }
        return n;
    }

    private static LocalTime time(String hhmm, String raw) {
        String[] p = hhmm.split(":");
        try {
            return LocalTime.of(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
        } catch (DateTimeException e) {
            throw bad(raw);
        }
    }

    private static IllegalArgumentException bad(String raw) {
        return new IllegalArgumentException("not a schedule like \"every monday 04:00\", \"every 30 days 04:00\", "
                + "\"every 12 hours\", \"monthly 1 04:00\" or \"never\": " + raw);
    }
}
