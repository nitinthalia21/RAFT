package com.smbc.raft.core.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;

import static com.smbc.raft.core.helper.BambooDetector.isBamboo;

import com.smbc.raft.core.data.TestDataManager;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class BrowserInstance {

    private static ConcurrentHashMap<Long, Browser> browsers = new ConcurrentHashMap<>();

    public static Browser getBrowser() {
        long threadId = Thread.currentThread().getId();
        Path fPath = Paths.get(TestDataManager.getInstance().getFeaturePath());
        if (browsers.get(threadId) == null) {
            CompletableFuture<Browser> future = CompletableFuture.supplyAsync(() -> {
                Playwright playwright = Playwright.create();
                BrowserType.LaunchOptions browserOptions;

                if (isBamboo()) {
                    browserOptions = new BrowserType.LaunchOptions()
                            .setHeadless(false)
                            .setDownloadsPath(fPath)
                            .setExecutablePath(Path.of("C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe"));
                } else {
                    List<String> args = List.of("--start-maximized");
                    browserOptions = new BrowserType.LaunchOptions()
                            .setDownloadsPath(fPath)
                            .setHeadless(false)
                            .setArgs(args);
                }

                return playwright.chromium().launch(browserOptions);
            });

            try {
                Browser browser = future.get(2, TimeUnit.MINUTES);
                browsers.put(threadId, browser);
            } catch (TimeoutException e) {
                future.cancel(true);
                throw new RuntimeException("Browser launch timed out after 2 minutes", e);
            } catch (Exception e) {
                throw new RuntimeException("Failed to launch browser", e);
            }
        }

        return browsers.get(threadId);
    }
}
