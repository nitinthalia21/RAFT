package com.smbc.raft.core.web.factory;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.BrowserType.LaunchOptions;
import com.microsoft.playwright.Playwright;

import java.nio.file.Path;

import static com.smbc.raft.core.helper.BambooDetector.isBamboo;

public enum BrowserFactory {
    CHROMIUM {
        @Override
        public Browser createInstance(final Playwright playwright) {
            return playwright.chromium().launch(options());
        }
    },

    FIREFOX {
        @Override
        public Browser createInstance(final Playwright playwright) { return playwright.firefox().launch(options()); }
    },

    WEBKIT {
        @Override
        public Browser createInstance(final Playwright playwright) { return playwright.webkit().launch(options()); }
    };

    public LaunchOptions options() {
        // TODO - Read Headless mode and slow-motion properties using configuration

        if (isBamboo()) {
            return new BrowserType.LaunchOptions()
                    .setHeadless(true)
                    .setExecutablePath(Path.of("C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe"));
        } else {
            return new BrowserType.LaunchOptions()
                    .setHeadless(false)
                    .setSlowMo(100);
        }

    }

    public abstract Browser createInstance(final Playwright playwright);
}
