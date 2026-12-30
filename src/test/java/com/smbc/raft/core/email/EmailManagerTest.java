package com.smbc.raft.core.email;

import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Builds messages only; nothing is sent. */
public class EmailManagerTest {

    @Test
    public void readsSampleXmlWithDefaultsForMissingTimeouts() {
        EmailConfig config = new EmailXmlReader().read();
        assertEquals("smtp.example.test", config.getSmtpHost());
        assertEquals("25", config.getSmtpPort());
        assertEquals(15_000, config.getConnectionTimeoutMillis());
        assertEquals(30_000, config.getReadTimeoutMillis());
    }

    @Test
    public void readWithRecipientsOverridesTheXmlList() {
        assertEquals("sftr@example.test",
                new EmailXmlReader().readWithRecipients(" sftr@example.test ").getDistributionList());
        assertThrows(IllegalArgumentException.class, () -> new EmailXmlReader().readWithRecipients(" "));
    }

    @Test
    public void plainHtmlMessageHasRecipientsAndOneBodyPart() throws Exception {
        MimeMessage message = EmailManager.createMessage(
                new EmailXmlReader().read(), null, "Run summary", "<b>ok</b>", null);
        assertEquals(2, message.getRecipients(Message.RecipientType.TO).length);
        assertEquals("Run summary", message.getSubject());
        assertEquals(1, ((MimeMultipart) message.getContent()).getCount());
    }

    @Test
    public void inlineImageAndAttachmentAreAdded() throws Exception {
        Path image = Files.createTempFile("chart", ".png");
        Path zip = Files.createTempFile("masterthought", ".zip");
        Files.write(image, new byte[]{1, 2, 3});
        Files.write(zip, new byte[]{4, 5});
        try {
            HtmlEmailContent content = new HtmlEmailContent("<img src=\"cid:chart\">", Map.of("chart", image));
            MimeMessage message = EmailManager.createMessage(
                    new EmailXmlReader().read(), null, "Run summary", content, zip.toFile());
            assertEquals(2, ((MimeMultipart) message.getContent()).getCount()); // related + attachment

            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            message.writeTo(raw);
            String mime = raw.toString(StandardCharsets.US_ASCII);
            assertTrue(mime.contains("multipart/related"));
            assertTrue(mime.contains("Content-ID: <chart>"));
            assertTrue(mime.contains("Content-Disposition: attachment"));
        } finally {
            Files.deleteIfExists(image);
            Files.deleteIfExists(zip);
        }
    }

    @Test
    public void invalidSettingsAreRejected() {
        EmailConfig config = new EmailXmlReader().read();
        config.setSmtpPort("70000");
        assertThrows(IllegalArgumentException.class,
                () -> EmailManager.createMessage(config, null, "s", "b", null));

        EmailConfig auth = new EmailXmlReader().read();
        auth.setSmtpAuth(true);
        assertThrows(IllegalArgumentException.class,
                () -> EmailManager.createMessage(auth, null, "s", "b", null));

        assertThrows(IllegalArgumentException.class, () -> new EmailConfig().setReadTimeoutMillis(0));
        assertThrows(java.io.IOException.class, () -> EmailManager.createMessage(
                new EmailXmlReader().read(), null, "s", "b", new File("missing.zip")));
    }
}
