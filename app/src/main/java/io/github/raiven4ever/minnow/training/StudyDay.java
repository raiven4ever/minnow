package io.github.raiven4ever.minnow.training;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Local calendar boundaries, including 23 and 25 hour days. */
public record StudyDay(long start, long end, int weekday, LocalDate date, int hour, ZoneId zone) {
    public static StudyDay at(long now, int hour) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        if (boundary(date, hour, zone) > now) date = date.minusDays(1);
        return new StudyDay(boundary(date, hour, zone), boundary(date.plusDays(1), hour, zone),
                date.getDayOfWeek().getValue() - 1, date, hour, zone);
    }

    private static long boundary(LocalDate date, int hour, ZoneId zone) {
        return date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli();
    }

    public long after(int days) { return boundary(date.plusDays(days), hour, zone); }

    public long daysSince(long prior) {
        return ChronoUnit.DAYS.between(Instant.ofEpochMilli(prior).atZone(zone).toLocalDate(), date);
    }
}
