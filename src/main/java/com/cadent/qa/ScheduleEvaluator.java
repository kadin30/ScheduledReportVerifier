package com.cadent.qa;

import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ScheduleEvaluator {

    public static boolean isExpectedToday(ReportConfig config) {
        var todayEst = ZonedDateTime.now(ZoneId.of("America/New_York"));

        return switch (config.frequency().toUpperCase()) {
            case "DAILY" -> true;
            case "WEEKLY" -> config.schedule().contains(todayEst.getDayOfWeek().name());
            case "MONTHLY" -> config.schedule().contains(String.valueOf(todayEst.getDayOfMonth()));
            default -> false;
        };
    }
}
