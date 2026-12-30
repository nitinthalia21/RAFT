package com.smbc.raft.core.email;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;

/**
 * HTML body of an email plus the images it embeds.
 *
 * <p>Each key of {@link #getInlineImages()} is a Content-ID: the HTML refers to it as
 * {@code <img src="cid:KEY">} and {@link EmailManager} attaches the file under {@code <KEY>}.
 */
public final class HtmlEmailContent {

    private final String html;
    private final Map<String, Path> inlineImages;

    public HtmlEmailContent(String html, Map<String, Path> inlineImages) {
        this.html = Objects.requireNonNull(html, "html");
        this.inlineImages = Map.copyOf(inlineImages);
        for (String contentId : this.inlineImages.keySet()) {
            if (!contentId.matches("[A-Za-z0-9._-]+")) {
                throw new IllegalArgumentException("Invalid inline image content ID: " + contentId);
            }
        }
    }

    public String getHtml() { return html; }

    public Map<String, Path> getInlineImages() { return inlineImages; }
}
