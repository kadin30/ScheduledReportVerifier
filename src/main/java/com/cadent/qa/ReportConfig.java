package com.cadent.qa;

import java.util.List;

public record ReportConfig(String reportName, String frequency, List<String> schedule) {

}
