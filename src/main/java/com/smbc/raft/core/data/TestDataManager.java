package com.smbc.raft.core.data;

import com.smbc.raft.core.config.JsonConfig;
import com.smbc.raft.core.config.ProfileConfig;
import com.smbc.raft.core.data.tracker.DataTableEnrichSaveAs;
import com.smbc.raft.core.helper.FileUtils;
import com.smbc.raft.core.helper.IDGenerator;
import com.smbc.raft.steps.Hooks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class TestDataManager {

    private static boolean setUpDone = false;

    private HashMap<String, String> testData;

    public HashMap<String, String> getExternalTestData() {
        return externalTestData;
    }

    private HashMap<String, String> externalTestData;
    private static HashMap<Integer, TestDataManager> testDataMgr = new HashMap<>();

    public static String getTestResLocation() {
        return testResLocation;
    }

    private static String testResLocation;

    public String getFeaturePath() {
        return featurePath;
    }

    private String featurePath;
    private String jsonPath;
    private String featureName;
    private JsonConfig jsonManager;
    private String environment;

    public String getTestcaseId() {
        return testcaseId;
    }

    private String testcaseId;

    private TestDataManager() {
        this.testData = new HashMap<>();
        this.externalTestData = new HashMap<>();
    }

    public static TestDataManager getInstance() {
        /**
         * We need to maintain a list of testdata manager instance with thread id
         * This will help in running tests in parallel as we need
         */
        Integer threadId = (int) Thread.currentThread().getId();
        if (testDataMgr.get(threadId) == null) {
            ThreadLocal<TestDataManager> threadLocaltestDataManager = new ThreadLocal<>();
            threadLocaltestDataManager.set(new TestDataManager());
            testDataMgr.put(threadId, threadLocaltestDataManager.get());
        }
        return testDataMgr.get(threadId);
    }

    public void testEnvSetup() {
        // we will run setup only for one scenario
        if (setUpDone) {
            return;
        }

        environment = System.getProperty("env");
        if (environment == null) {
            throw new RuntimeException("Please provide env property as argument to the tests, for ex: -Denv=QA5");
        }
        String tCycle = ProfileConfig.getInstance().getProperty("TestCycle");
        if (tCycle == null || tCycle == "") {
            IDGenerator id = new IDGenerator();
            tCycle = id.getAlphaNumericString(4);
            ProfileConfig.getInstance().addProperty("TestCycle", tCycle);
            ProfileConfig.getInstance().saveProperties();
        }

        String testLocation = ProfileConfig.getInstance().getProperty("TestRunLocation");
        if (testLocation == null) {
            testLocation = Path.of(System.getProperty("user.dir"), environment, "target").toString();
        }
        this.testResLocation = Path.of(testLocation, environment, tCycle).toString();
        FileUtils fileUtil = new FileUtils();
        fileUtil.createDirectory(this.testResLocation);
        System.out.println("################################################################");
        System.out.println("Environment : \t" + environment);
        System.out.println("Test Cycle : \t" + tCycle);
        System.out.println("Test Results : \t" + testResLocation);
        System.out.println("################################################################");
        setUpDone = true;
    }

    public void featureSetup(String featurePath) {
        String[] featureParts = featurePath.split("/");
        this.featureName = featureParts[featureParts.length - 1];
        this.featurePath = Path.of(this.testResLocation, featurePath).toString();
        this.jsonPath = Path.of(this.featurePath, "TestData.json").toString();
        FileUtils fileUtil = new FileUtils();
        if (!Files.exists(Path.of(jsonPath))) {
            fileUtil.createFile(jsonPath, "{}");
        } else {
            String content = fileUtil.getFileContent(jsonPath);
            if (content.isEmpty()) {
                fileUtil.createFile(jsonPath, "{}");
            }
        }
        this.jsonManager = new JsonConfig(jsonPath);
        Hooks.getScenario().log("Feature Directory : " + this.featurePath);
        fileUtil.createDirectory(this.featurePath);
    }

    public void saveInputFile(String type, String fileName, String fileContent) {
        FileUtils fileUtil = new FileUtils();
        String filePath = Path.of(this.featurePath, "Input", type).toString();
        fileUtil.createFileWithName(filePath, fileName, fileContent);
    }

    public void saveOutputFile(String type, String fileName, String fileContent) {
        FileUtils fileUtil = new FileUtils();
        String filePath = Path.of(featurePath, "Output", type).toString();
        fileUtil.createFileWithName(filePath, fileName, fileContent);
    }

    public String getInputFileContent(String type, String fileName) {
        FileUtils fileUtil = new FileUtils();
        String filePath = Path.of(featurePath, "Input", type, fileName).toString();
        try {
            return fileUtil.getFileContent(filePath);
        } catch (RuntimeException err) {
            return null;
        }
    }

    public void addTestData(String testDataName, String testDataValue) {
        if (testDataName.startsWith(DataTableEnrichSaveAs.saveAsPrefix)) {
            testDataName = testDataName.replace(DataTableEnrichSaveAs.saveAsPrefix, "");
        }
        testDataName = testDataName.replaceAll("\\s->\\s", "."); // replace -> with .
        testDataName = testDataName.replaceAll("<", "");
        testDataName = testDataName.replaceAll(">", "");
        testcaseId = testDataName.split("\\.")[0];
        testData.put(testDataName, testDataValue);
    }

    public void addExternalTestData(String testDataName, String testDataValue) {
        if (testDataName.startsWith(DataTableEnrichSaveAs.saveAsPrefix)) {
            testDataName = testDataName.replace(DataTableEnrichSaveAs.saveAsPrefix, "");
        }
        testDataName = testDataName.replaceAll("<", "");
        testDataName = testDataName.replaceAll(">", "");
        externalTestData.put(testDataName, testDataValue);
    }

    public String getTestData(String testDataName) {
        testDataName = testDataName.replaceAll("\\s->\\s", "."); // replace -> with .
        testDataName = testDataName.replaceAll("<", "");
        testDataName = testDataName.replaceAll(">", "");
        testcaseId = testDataName.split("\\.")[0];
        String testDataValue = testData.get(testDataName);
        if (testDataValue == null) {
            //read it from json
            testDataValue = this.jsonManager.getProperty(testDataName);
        }
        // finally try once with external test data.
        if (testDataValue == null) {
            testDataValue = externalTestData.get(testDataName);
        }
        // still if its null, raise an appropriate exception
        if (testDataValue == null) {
            throw new RuntimeException("Could not resolve test data : " + testDataName);
        }
        return testDataValue;
    }

    public void saveTestData() {
        for (Map.Entry<String, String> entry : this.testData.entrySet()) {
            this.jsonManager.addProperty(entry.getKey(), entry.getValue());
        }
        this.jsonManager.saveProperties();
    }
}
