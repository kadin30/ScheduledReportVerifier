package com.cadent.qa;

import com.opencsv.CSVReader;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StgDataSchemaValidationTest {

    private static final String STG_DATA_DIR = "src/test/resources/STG_DATA"; // Update path as needed
    private static final String REFERENCE_EXCEL_PATH = "src/test/resources/Reference_Dimensions.xlsx"; // Update path

    // Cache to hold Expected Schemas: Map<"api-uri-name", List<"Expected Headers">>
    private static final Map<String, List<String>> EXPECTED_SCHEMAS = new HashMap<>();

    @BeforeAll
    static void loadReferenceSchemas() throws Exception {
        try (InputStream is = new FileInputStream(REFERENCE_EXCEL_PATH);
             Workbook workbook = new XSSFWorkbook(is)) {

            Sheet sheet = workbook.getSheet("Metrics_Dimensions");
            assertNotNull(sheet, "Could not find tab 'Metrics_Dimensions' in reference Excel");

            Row apiUriRow = sheet.getRow(0);
            Map<Integer, String> columnToUriMap = new HashMap<>();
            DataFormatter formatter = new DataFormatter(); // safely extracts strings from any cell type

            // 1. Read Row 1 to establish the columns (The API URI names)
            for (Cell cell : apiUriRow) {
                String apiUri = formatter.formatCellValue(cell).trim();
                if (!apiUri.isEmpty()) {
                    columnToUriMap.put(cell.getColumnIndex(), apiUri);
                    EXPECTED_SCHEMAS.put(apiUri, new ArrayList<>()); // Initialize list for this URI
                }
            }

            // 2. Read the remaining rows downwards to populate the expected headers
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                for (Map.Entry<Integer, String> entry : columnToUriMap.entrySet()) {
                    Cell cell = row.getCell(entry.getKey());
                    if (cell != null) {
                        String cellValue = formatter.formatCellValue(cell).trim();
                        // Ignore blank and "n/a"
                        if (!cellValue.isEmpty() && !cellValue.equalsIgnoreCase("n/a")) {
                            EXPECTED_SCHEMAS.get(entry.getValue()).add(cellValue);
                        }
                    }
                }
            }
        }
    }

    // MethodSource: Scans the directory and feeds CSV files to the test
    static Stream<Arguments> scanStgDataDirectory() throws Exception {
        Path stgDir = Paths.get(STG_DATA_DIR);
        if (!Files.exists(stgDir)) {
            return Stream.empty();
        }

        return Files.walk(stgDir)
                .filter(Files::isRegularFile)
                .filter(path -> path.toString().toLowerCase().endsWith(".csv"))
                .map(path -> {
                    String fileName = path.getFileName().toString();
                    // Extract prefix: "campaign-spend_123.csv" -> "campaign-spend"
                    String apiUriName = fileName.contains("_")
                            ? fileName.substring(0, fileName.indexOf('_'))
                            : fileName.replace(".csv", "").replace(".CSV", "");

                    return Arguments.of(path.toFile(), apiUriName);
                });
    }

    @ParameterizedTest(name = "Verify CSV Schema for {0} (API: {1})")
    @MethodSource("scanStgDataDirectory")
    void testStgDataFileMatchesExpectedSchema(File stgFile, String apiUri) throws Exception {
        // 1. Verify we actually have a reference column for this file prefix
        List<String> expectedHeaders = EXPECTED_SCHEMAS.get(apiUri);
        assertNotNull(expectedHeaders,
                "No reference schema found for API URI: '" + apiUri + "'. Please check the file prefix and Reference Excel.");

        // 2. Read the actual headers from Row 1 of the STG_DATA CSV file
        List<String> actualHeaders = new ArrayList<>();
        try (Reader reader = new FileReader(stgFile);
             CSVReader csvReader = new CSVReader(reader)) {

            String[] headerRow = csvReader.readNext(); // Reads just the first line

            if (headerRow != null) {
                for (String header : headerRow) {
                    String trimmedHeader = header.trim();
                    if (!trimmedHeader.isEmpty()) {
                        actualHeaders.add(trimmedHeader);
                    }
                }
            }
        }

        // 3. Assert using AssertJ (Strict matching, ignores order)
        assertThat(actualHeaders)
                .as("Header validation for CSV file: %s", stgFile.getName())
                .containsExactlyInAnyOrderElementsOf(expectedHeaders);
    }
}