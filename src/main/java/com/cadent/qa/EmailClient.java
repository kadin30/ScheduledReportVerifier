package com.cadent.qa;

import javax.mail.*;
import javax.mail.search.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EmailClient {

    private final String username;
    private final String password;

    // Matches the Google Storage signed URL structure
    private static final Pattern GCS_URL_PATTERN = Pattern.compile("(https://storage\\.googleapis\\.com/[^\\s\"'>]+)");

    public EmailClient(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public Optional<ReportDeliveryInfo> getReportDeliveryInfo(String reportName) throws Exception {
        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");

        Session session = Session.getInstance(props);
        try (Store store = session.getStore("imaps")) {
            store.connect("imap.gmail.com", username, password);

            try (Folder inbox = store.getFolder("INBOX")) {
                inbox.open(Folder.READ_ONLY);

                // Search for "Report Generated" received today
                Date todayMidnight = Date.from(LocalDate.now(ZoneId.of("America/New_York"))
                        .atStartOfDay(ZoneId.systemDefault()).toInstant());

                SearchTerm searchTerm = new AndTerm(
                        new SubjectTerm("Report Generated"),
                        new ReceivedDateTerm(ComparisonTerm.GE, todayMidnight)
                );

                Message[] messages = inbox.search(searchTerm);

                for (Message message : messages) {
                    String emailContent = getTextFromMessage(message);

                    if (emailContent.contains(reportName)) {
                        // 1. Get the time
                        Date receivedDate = message.getReceivedDate();
                        ZonedDateTime estTime = receivedDate.toInstant().atZone(ZoneId.of("America/New_York"));

                        // 2. Extract the download link and check file size
                        long fileSize = 0;
                        Matcher matcher = GCS_URL_PATTERN.matcher(emailContent);
                        if (matcher.find()) {
                            String downloadUrl = matcher.group(1);

                            // FIX: Unescape HTML ampersands from the email body
                            downloadUrl = downloadUrl.replace("&amp;", "&");

                            fileSize = getFileSizeFromUrl(downloadUrl);
                        } else {
                            System.err.println("Found email for " + reportName + " but could not locate the GCS download link.");
                        }


                        return Optional.of(new ReportDeliveryInfo(estTime, fileSize));
                    }
                }
            }
        }
        return Optional.empty();
    }

    // HTTP GET request to get file size (HEAD fails on GET-signed GCS URLs)
    private long getFileSizeFromUrl(String fileUrl) {
        try {
            URL url = new URL(fileUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();

            // MUST be GET because the GCS URL was signed for a GET request
            connection.setRequestMethod("GET");
            connection.connect();

            int responseCode = connection.getResponseCode();

            if (responseCode == HttpURLConnection.HTTP_OK) { // 200 OK
                long contentLength = connection.getContentLengthLong();
                connection.disconnect();
                return contentLength;
            } else {
                System.err.println("GCS returned HTTP Error Code " + responseCode + " for URL: " + fileUrl);
                connection.disconnect();
                return 0; // Return 0 so the test fails
            }

        } catch (Exception e) {
            System.err.println("Failed to fetch file metadata from URL: " + e.getMessage());
            return 0;
        }
    }


    // Upgraded to handle Multipart emails properly (reading all parts, not just part 0)
    private String getTextFromMessage(Message message) throws Exception {
        Object content = message.getContent();
        if (content instanceof String) {
            return (String) content;
        } else if (content instanceof Multipart) {
            Multipart multipart = (Multipart) content;
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart bodyPart = multipart.getBodyPart(i);
                if (bodyPart.isMimeType("text/plain") || bodyPart.isMimeType("text/html")) {
                    result.append(bodyPart.getContent().toString());
                }
            }
            return result.toString();
        }
        return "";
    }
}
