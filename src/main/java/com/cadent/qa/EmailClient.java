package com.cadent.qa;

import javax.mail.*;
import javax.mail.search.*;
import java.time.ZonedDateTime;
import java.util.Properties;
import java.util.Date;
import java.time.LocalDate;
import java.time.ZoneId;

public class EmailClient {

    private final String username;
    private final String password;

    public EmailClient(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public java.util.Optional<java.time.ZonedDateTime> getReportDeliveryTime(String reportName) throws Exception {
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
                    if (getTextFromMessage(message).contains(reportName)) {
                        // Found it! Convert the email's Date to EST ZonedDateTime
                        Date receivedDate = message.getReceivedDate();
                        ZonedDateTime estTime = receivedDate.toInstant().atZone(ZoneId.of("America/New_York"));
                        return java.util.Optional.of(estTime);
                    }
                }
            }
        }
        return java.util.Optional.empty();
    }

    // Helper to extract text from emails (which are often multipart HTML/Plaintext)
    private String getTextFromMessage(Message message) throws Exception {
        if (message.isMimeType("text/plain") || message.isMimeType("text/html")) {
            return message.getContent().toString();
        } else if (message.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) message.getContent();
            return multipart.getBodyPart(0).getContent().toString();
        }
        return "";
    }
}
