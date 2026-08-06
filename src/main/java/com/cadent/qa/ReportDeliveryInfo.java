package com.cadent.qa;

import java.time.ZonedDateTime;

public record ReportDeliveryInfo(ZonedDateTime deliveryTime, long sizeInBytes) {
}
