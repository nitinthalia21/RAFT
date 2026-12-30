package com.smbc.raft.core.email;

import org.junit.After;
import org.junit.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class FrameworkEmailConfigReaderTest {

    private static final String FRAMEWORK_XML = "Config/email/framework-email.xml";
    private static final String OVERRIDE = "sftr.email.recipients";

    @After
    public void clearOverride() {
        System.clearProperty(OVERRIDE);
    }

    @Test
    public void readsFrameworkSettings() {
        FrameworkEmailConfig config = new FrameworkEmailConfigReader().read(FRAMEWORK_XML);
        assertTrue(config.isEmailEnabled());
        assertEquals("SFTR", config.getFrameworkName());
        assertEquals("QA5", config.getEnvironment());
        assertEquals("target/cucumber.json", config.getReportJsonPath());
        assertNull(config.getReportZipPath());
    }

    @Test
    public void smtpFromCoreXmlRecipientsFromFrameworkXml() throws Exception {
        EmailConfig smtp = new FrameworkEmailConfigReader().readSmtpConfig(FRAMEWORK_XML, OVERRIDE);
        assertEquals("smtp.example.test", smtp.getSmtpHost());
        assertEquals("sftr-qa@example.test", smtp.getDistributionList());
    }

    @Test
    public void systemPropertyOverridesRecipients() throws Exception {
        System.setProperty(OVERRIDE, " ops@example.test ");
        assertEquals("ops@example.test",
                new FrameworkEmailConfigReader().readSmtpConfig(FRAMEWORK_XML, OVERRIDE).getDistributionList());

        System.setProperty(OVERRIDE, "${recipients}");
        assertThrows(IllegalArgumentException.class,
                () -> new FrameworkEmailConfigReader().readSmtpConfig(FRAMEWORK_XML, OVERRIDE));
    }

    @Test
    public void inlineImageContentIdIsValidated() {
        assertThrows(IllegalArgumentException.class,
                () -> new HtmlEmailContent("<p/>", Map.of("bad id>", Path.of("x.png"))));
    }
}
