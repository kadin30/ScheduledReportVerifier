package com.cadent.qa;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.InputStream;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportDeliveryTest {

    // credentials here or Environment Variables
    private final EmailClient emailClient = new EmailClient("cadentqareports@gmail.com", "tiks tjav rqzs uhas");

    static List<ReportConfig> loadReports() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream is = ReportDeliveryTest.class.getResourceAsStream("/reports.json")) {
            return mapper.readValue(is, new TypeReference<>() {
            });
        }
    }

    @ParameterizedTest(name = "Verify {0}")
    @MethodSource("loadReports")
    void testReportDelivery(ReportConfig config) throws Exception {
        // 1. Check if expected today
        Assumptions.assumeTrue(ScheduleEvaluator.isExpectedToday(config),
                "Report [" + config.reportName() + "] is not scheduled for today. Skipping.");

        // We now fetch the aggregated delivery info instead of just the time
        Optional<ReportDeliveryInfo> deliveryInfoOpt = emailClient.getReportDeliveryInfo(config.reportName());

        // 2. Assert it was actually delivered
        assertTrue(deliveryInfoOpt.isPresent(), "Missing delivery email for report: " + config.reportName());

        ReportDeliveryInfo info = deliveryInfoOpt.get();

        // 3. Assert the delivery time falls within a certain time (03:30 - 06:30 EST)
        LocalTime actualTime = info.deliveryTime().toLocalTime();
        LocalTime windowStart = LocalTime.of(3, 30);
        LocalTime windowEnd = LocalTime.of(6, 30);

        boolean isWithinWindow = !actualTime.isBefore(windowStart) && !actualTime.isAfter(windowEnd);

        assertTrue(isWithinWindow,
                String.format("Report %s expected between 03:30 and 06:30 EST, but arrived at %s",
                        config.reportName(), actualTime));

        // 4. Assert the file contains data (Size > 2KB / 2048 bytes)
        assertTrue(info.sizeInBytes() > 1500,
                String.format("Report %s arrived on time but contains no data! File size is only %d bytes.",
                        config.reportName(), info.sizeInBytes()));
    }
}
