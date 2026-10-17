package com.smbc.raft.core.feeds;


import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.TestDataManager;
import com.smbc.raft.core.date.DateManager;
import com.smbc.raft.core.helper.FileUtils;
import com.smbc.raft.core.helper.IDGenerator;
import com.smbc.raft.core.mq.MQManager;
import com.smbc.raft.core.template.TemplateManager;
import com.smbc.raft.steps.Hooks;
import freemarker.template.TemplateException;
import io.cucumber.datatable.DataTable;

import java.io.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public class Feed {


    private String type;
    private String uniqueRef;
    private String action;
    private String templateDir;
    private String server;
    private String destination;
    private String mode;
    private TestDataManager testDataManager;
    private DateManager dateManager;

    private void setUniqueRef() { this.uniqueRef = new IDGenerator().getNumericString(12); }

    private void sendFeed(String feed) {
        Hooks.getScenario().log("Mode :" + mode);
        Hooks.getScenario().log("Feed :\n" + feed);
        if (this.mode.equals("MQ")) {
            Hooks.getScenario().log("Destination :" + destination);
            MQManager mqMgr = new MQManager(mode + "." + server);
            mqMgr.publish(destination, feed);
        } else if (this.mode.equals("FileLocation")) {
            RunConfig config = RunConfig.getInstance();
            String fileServer = config.getProperty(mode + "." + server + "." + "BaseDirectory");
            String finalDestination = Path.of(fileServer, destination).toString();
            Hooks.getScenario().log("Destination :" + finalDestination + "/" + uniqueRef + ".txt");
            FileUtils fileUtils = new FileUtils();
            fileUtils.createFileWithName(finalDestination, uniqueRef + ".txt", feed);
        }
    }

    private Feed(FeedBuilder builder) {
        this.type = builder.type;
        this.action = builder.action;
        this.server = builder.server;
        this.destination = builder.destination;
        this.mode = builder.mode;
        this.templateDir = builder.templateDir;
        this.testDataManager = TestDataManager.getInstance();
        this.dateManager = new DateManager();
    }


    // Builder Class
    public static class FeedBuilder {
        private String type;
        private String server;

        public FeedBuilder setAction(String action) {
            this.action = action;
            return this;
        }


        private String action;
        private String mode;
        private String destination;
        private String templateDir;

        public FeedBuilder(String type) { this.type = type; }

        public FeedBuilder setMode(String mode) {
            this.mode = mode;
            return this;
        }

        public FeedBuilder setTemplateDir(String templateDir) {
            this.templateDir = templateDir;
            return this;
        }

        public FeedBuilder setDestination(String destination) {
            this.destination = destination;
            return this;
        }

        public FeedBuilder setServer(String server) {
            this.server = server.toUpperCase();
            return this;
        }

        public Feed build() { return new Feed(this); }

    }

    private String saveOriginReference(Map feedDetail, String feedContent) {
        String originReferenceColumnValue = (String) feedDetail.get("Origin Reference");
        if (originReferenceColumnValue != null) {
            if (originReferenceColumnValue.startsWith("Save as <") && originReferenceColumnValue.endsWith(">")) {
                feedContent = feedContent.replace(originReferenceColumnValue, uniqueRef);
                originReferenceColumnValue = originReferenceColumnValue.replaceAll("Save as <", "");
                originReferenceColumnValue = originReferenceColumnValue.replaceAll(">", "");
            }
            testDataManager.addTestData(originReferenceColumnValue, uniqueRef);
        }
        testDataManager.addTestData("CreatedAt", dateManager.getCurrentTimeStamp());
        return feedContent;
    }

    private void saveInputFile(String feedContent) {
        TestDataManager testDataManager = TestDataManager.getInstance();
        testDataManager.saveInputFile(this.type, uniqueRef + "." + mode, feedContent);
    }

    public void createFeed(DataTable feedDetailsTable) {

        List<Map<String, String>> feedDetails = feedDetailsTable.asMaps();
        TemplateManager templateObj = TemplateManager.getInstance();
        for (var feedDetail : feedDetails) {
            try {
                templateObj.setTemplate(Path.of(templateDir, feedDetail.get("Template")).toString());
                String feedContent = templateObj.process(feedDetail);
                for (var key : feedDetail.keySet()) {
                    feedContent = feedContent.replaceAll("\\{" + key + "\\}", feedDetail.get(key));
                }
                setUniqueRef();
                feedContent = feedContent.replaceAll("\\{Transaction Number\\}", uniqueRef);
                saveInputFile(feedContent);
                feedContent = saveOriginReference(feedDetail, feedContent);
//                System.out.println("Feed : " + feedContent);
                sendFeed(feedContent);
            } catch (IOException e) {
                throw new RuntimeException(e);
            } catch (TemplateException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
