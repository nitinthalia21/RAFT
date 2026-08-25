package com.smbc.raft.test.config;

import com.smbc.raft.core.config.ProfileConfig;
import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.helper.FileUtils;
import junit.framework.TestCase;

import java.io.File;
import java.nio.file.Path;
import java.util.Properties;

public class ConfigTest extends TestCase {

    private final String env = "TestEnv";
    private final String profile = "TestProfile";
    private final String envFile = String.valueOf(Path.of(System.getProperty("user.dir"), "Config", env + ".xml"));
    private final String profileFile = String.valueOf(Path.of(System.getProperty("user.dir"), "Config", profile + ".xml"));

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        Properties props = System.getProperties();
        props.setProperty("Env", "TestEnv");
        props.setProperty("Profile", "TestProfile");
        String envXML = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\" ?>\n" +
                "<Environment>\n" +
                "    <Url>\n" +
                "        <Gloss>https://ipeqa.broadridge.com/SMBCQA5/te/</Gloss>\n" +
                "        <DWH>....</DWH>\n" +
                "    </Url>\n" +
                "    <Users>\n" +
                "        <Gloss>\n" +
                "            <defaultuser>\n" +
                "                <username>AUTODEFAULT1</username>\n" +
                "                <password>Test@456</password>\n" +
                "            </defaultuser>\n" +
                "        </Gloss>\n" +
                "    </Users>\n" +
                "</Environment>";
        String profileXML = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\" ?>\n" +
                "<Profile>\n" +
                "    <Browser>edge</Browser>\n" +
                "    <SeleniumHub>http://127....</SeleniumHub>\n" +
                "    <TOMSMode>MQ</TOMSMode>\n" +
                "</Profile>";
        FileUtils.write(new File(envFile), envXML);
        FileUtils.write(new File(profileFile), profileXML);
    }

    @Override
    protected void tearDown() throws Exception {
        super.tearDown();
        FileUtils.delete(new File(envFile));
        FileUtils.delete(new File(profileFile));
    }

    public void testXMLRead(){
        RunConfig configobj1 = RunConfig.getInstance();
        String urlGloss = configobj1.getProperty("Url.Gloss");
        String teUser = configobj1.getProperty("Users.Gloss.defaultuser.username");
        assertEquals(urlGloss, "https://ipeqa.broadridge.com/SMBCQA5/te/");
        assertEquals(teUser, "AUTODEFAULT1");

        ProfileConfig profileobj1 = ProfileConfig.getInstance();
        String browser = profileobj1.getProperty("Browser");
        String tomsMode = profileobj1.getProperty("TOMSMode");
        assertEquals(browser, "edge");
        assertEquals(tomsMode, "MQ");
    }
}
