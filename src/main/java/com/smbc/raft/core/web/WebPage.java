package com.smbc.raft.core.web;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import com.smbc.raft.core.config.ConfigReader;
import com.smbc.raft.core.config.ConfigReaderFactory;
import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.CompareDataTable;
import com.smbc.raft.core.session.SessionDataManager;
import com.smbc.raft.steps.Hooks;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class WebPage {

    protected Page page;
    protected CompareDataTable compareDataTable;
    protected WebTable webTable;

    public WebPage() {
        page = (Page) SessionDataManager.getInstance().getSessionData("Website");
        compareDataTable = new CompareDataTable();
        webTable = new WebTable();
    }

    public void openWebPage(String webSite) {
        RunConfig configObj = RunConfig.getInstance();
        String websiteURL = configObj.getProperty("Website." + webSite + ".URL");
        Hooks.getScenario().log("Opening URL for " + webSite + " : " + websiteURL);
        BrowserContext context = BrowserInstance.getBrowser().newContext();
        page = context.newPage();
        SessionDataManager.getInstance().setSessionData("Website", page);
        page.navigate(websiteURL);
    }

    protected HashMap<String, Object> getScreenSectionConfig(String screenConfigFile, String sectionType) {
        Map<String, Object> screenConfig;
        String filePath = String.valueOf(Path.of(System.getProperty("user.dir"), "config//screen//enquiry", screenConfigFile));

        ConfigReader configReader = ConfigReaderFactory.getConfigReader(filePath);

        try {
            screenConfig = configReader.readConfiguration(Path.of(filePath));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        HashMap<String, Object> screenConfigDetails = (HashMap) screenConfig.get(sectionType);
        return screenConfigDetails;
    }

    public String pickFirstVisibleLocator(ArrayList<String> locators) {
        /**
         * This function checks for locators and returns which it finds on current page.
         */
        String visibileLocator = null;
        for (String locator : locators
        ) {
            if (page.locator(locator).isVisible()) {
                visibileLocator = locator;
                break;
            }
        }
        return visibileLocator;
    }


    public void clickButton(String buttonName) {
        Locator button = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setExact(true).setName(buttonName)).first();
        // Sometime buttons are href elements
        if (!button.isVisible()) {
            button = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setExact(true).setName(buttonName)).first();
        }
        button.scrollIntoViewIfNeeded();
        button.click();
        page.waitForLoadState(LoadState.NETWORKIDLE);
    }

    public void clickLink(String link) { textLink(link).click(); }

    public void clickButtonHeader(String buttonName) {
        page.getByTestId("header-content").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(buttonName)).click();
        Hooks.getScenario().log(page.title());
    }

    public void goToSection(String sectionName, String linkName) {
        page.locator("#product-navigation-menu").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(linkName)).dblclick();
        page.navigate("https://www.bbc.co.uk/sport/football/tables");
        Hooks.getScenario().log(page.title());
    }

    public String getElementText(String elementLocation){
        page.locator(elementLocation).isVisible();
        page.locator(elementLocation).focus();
        return page.locator(elementLocation).innerText();
    }

    protected Locator textLink(String linkName) {
        return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(linkName).setExact(true)).first();
    }

    protected void waitForScreenLoad() {
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);
        page.waitForLoadState();
        page.locator("#ajaxPageOverlay").isHidden();
    }

    protected void waitForElementToLoad(String elementLocator) {
        try {
            page.locator(elementLocator).waitFor();
        } catch (com.microsoft.playwright.TimeoutError err) {
        }
    }

    public void closeBrowser() {
        if (page != null) {
            page.close();
        }
    }

    public void pauseExecution() { page.pause(); }

    public byte[] getScreenshot() {
        byte[] screenShotData = null;
        if (page != null) {
            try {
                screenShotData = page.screenshot();
            } catch (com.microsoft.playwright.PlaywrightException ex) {
            }
        }
        return screenShotData;
    }

}
