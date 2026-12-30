package com.smbc.raft.steps;

import com.smbc.raft.core.web.WebPage;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

public class WebSteps {

    WebPage webPage;

    public WebSteps() { webPage = new WebPage(); }

    @When("I pause to check UI")
    public void pauseExecution() { webPage.pauseExecution(); }

    @Then("then I close the browser")
    public void closePage() { webPage.closeBrowser(); }
}
