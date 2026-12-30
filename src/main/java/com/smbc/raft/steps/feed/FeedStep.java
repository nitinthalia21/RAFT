package com.smbc.raft.steps.feed;

import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.transformer.DataTransformer;
import com.smbc.raft.core.feeds.Feed;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import io.cucumber.datatable.DataTable;

import java.nio.file.Path;

public class FeedStep {


    @Given("following instrument is sent to Gloss")
    public void submitInstrumentToGloss(DataTable instrDetailsTable) {
        processFeed("Gloss", "MQ", "Instrument", "", "New", instrDetailsTable);
    }

    @Given("The following trade is sent to Gloss from Gin")
    public void submitTradeToGloss(DataTable tradeDetailsTable) {
        processFeed("Gloss", "MQ", "Trade", "", "New", tradeDetailsTable);
    }

    @Given("The following trade is sent to GIN from Bloomberg")
    public void submitXMLtoMQ(DataTable tradeDetailsTable) {
        processFeed("Gin", "MQ", "Trade", "BBGTOMS", "New", tradeDetailsTable);
    }

    @Given("The following trade is sent to GIN from ULLINK")
    public void submitUllinkTrade(DataTable tradeDetailsTable) {
        processFeed("ULLINK", "FileLocation", "Trade", "ULLINK", "New", tradeDetailsTable);
    }

    @Given("The following trade is sent to GIN from Leversys")
    public void submitLeversysTrade(DataTable tradeDetailsTable) {
        processFeed("Leversys", "FileLocation", "Trade", "Leversys", "New", tradeDetailsTable);
    }


    @Given("The following trade is sent to SUMO from Gloss")
    public void submitXMLtoMQSUMO(DataTable tradeDetailsTable) {
        processFeed("Sumo", "MQ", "Trade.Realtime", "", "New", tradeDetailsTable);
    }

    @When("The following trade amendment is sent to GIN from Bloomberg")
    public void submitAmendXMLtoMQ(DataTable tradeDetailsTable) {
        processFeed("Gin", "MQ", "Trade", "BBGTOMS", "Amend", tradeDetailsTable);
    }


    @When("The following trade cancellation is sent to GIN from Bloomberg")
    public void submitCancelXMLtoMQ(DataTable tradeDetailsTable) {
        processFeed("Gin", "MQ", "Trade", "BBGTOMS", "Cancel", tradeDetailsTable);
    }

    private void processFeed(String source, String mode, String feedType, String templateDir, String action,
                             DataTable inputData) {

        String tDir = String.valueOf(Path.of(System.getProperty("user.dir"), "resources/templates",
                feedType + "/" + templateDir));

        RunConfig configObj = RunConfig.getInstance();
        String dest = mode.equals("FileLocation") ? feedType + ".Incoming" : "QueueName." + feedType;
        String destination = configObj.getProperty(mode + "." + source.toUpperCase() + "." + dest);
        DataTransformer dataTransformer = new DataTransformer();
        dataTransformer.setExpectedOutput(inputData);
        inputData = (DataTable) dataTransformer.normalizeData();

        Feed fMgr = new Feed.FeedBuilder(feedType).setMode(mode)
                .setTemplateDir(tDir)
                .setServer(source)
                .setDestination(destination)
                .setAction(action).build();
        fMgr.createFeed(inputData);
    }

}
