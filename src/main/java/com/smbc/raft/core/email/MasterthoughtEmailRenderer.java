package com.smbc.raft.core.email;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.report.MasterThoughtReportGenerator;
import net.masterthought.cucumber.ReportBuilder;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts Masterthought's overview into inline-styled HTML and CID images without a browser.
 */
public final class MasterthoughtEmailRenderer {

    private static final Pattern CHART = Pattern.compile(
            "var\\s+chartData\\s*=\\s*(\\{.*?\\})\\s*;\\s*var\\s+context\\s*=\\s*"
                    + "document\\.getElementById\\(\\s*[\"']([^\"']+)[\"']\\s*\\)",
            Pattern.DOTALL);

    private MasterthoughtEmailRenderer() {
    }

    public static HtmlEmailContent render(Path reportDirectory) throws IOException {
        Path root = reportDirectory.toAbsolutePath().normalize();
        Path overview = root.resolve(ReportBuilder.BASE_DIRECTORY).resolve("overview-features.html");
        Document document = Jsoup.parse(Files.readString(overview, StandardCharsets.UTF_8));
        if (document.getElementById("tablesorter") == null || document.getElementById("build-info") == null) {
            throw new IOException("Masterthought overview is missing its build or feature statistics table");
        }
        Map<String, ChartData> charts = readCharts(document);
        Map<String, Path> images = new LinkedHashMap<>();
        Path assets = Files.createDirectories(root.resolve(MasterThoughtReportGenerator.EMAIL_ASSETS_DIRECTORY));
        for (Element canvas : document.select("canvas")) {
            String id = canvas.id();
            ChartData data = charts.get(id);
            if (data == null || !id.matches("[A-Za-z0-9._-]+")) {
                throw new IOException("Cannot render overview chart: " + id);
            }
            String contentId = "raft-masterthought-" + id;
            Path image = assets.resolve(contentId + ".png");
            String title = id.replace("-chart", "");
            title = title.substring(0, 1).toUpperCase(Locale.ROOT) + title.substring(1);
            drawChart(image, title, data);
            images.put(contentId, image);

            Element replacement = new Element("div").attr("id", id);
            replacement.appendElement("h3").text(title);
            replacement.appendElement("img").attr("src", "cid:" + contentId)
                    .attr("alt", title + " statistics").attr("width", "800");
            Element table = replacement.appendElement("table").attr("aria-label", title + " chart data");
            Element header = table.appendElement("thead").appendElement("tr");
            header.appendElement("th").text("Status");
            header.appendElement("th").text("Count");
            header.appendElement("th").text("Percentage");
            Element body = table.appendElement("tbody");
            long total = data.total();
            for (int i = 0; i < data.values.size(); i++) {
                Element row = body.appendElement("tr");
                row.appendElement("td").text(data.labels.get(i));
                row.appendElement("td").text(Long.toString(data.values.get(i)));
                row.appendElement("td").text(percentage(data.values.get(i), total));
            }
            canvas.replaceWith(replacement);
        }

        for (Element image : document.select("img[src]")) {
            String source = image.attr("src");
            if (source.startsWith("cid:")) {
                continue;
            }
            URI uri = URI.create(source);
            if (uri.isAbsolute() || source.startsWith("//")) {
                throw new IOException("Overview images must be local report assets: " + source);
            }
            Path local = overview.getParent().resolve(uri.getPath()).normalize().toRealPath();
            if (!local.startsWith(root.toRealPath())) {
                throw new IOException("Overview image is outside the report directory: " + source);
            }
            BufferedImage pixels = ImageIO.read(local.toFile());
            if (pixels == null) {
                throw new IOException("Unsupported overview image: " + source);
            }
            String contentId = "raft-overview-image-" + images.size();
            Path embedded = assets.resolve(contentId + ".png");
            writePng(pixels, embedded);
            images.put(contentId, embedded);
            image.attr("src", "cid:" + contentId);
        }

        document.select("script,link,meta,base,iframe,object,embed,.carousel-control,.carousel-indicators").remove();
        // Remove Masterthought report generation footer from email
        for (Element element : document.select("p, div, footer")) {

            String text = element.text().trim();

            if (text.startsWith("generate Cucumber HTML reports via:")
                    && text.contains("Jenkins Plugin")
                    && text.contains("Standalone")
                    && text.contains("Sandwich")
                    && text.contains("Maven")) {

                element.remove();
            }
        }
        for (Element link : document.select("a[href]")) {
            String href = link.attr("href").toLowerCase(Locale.ROOT);
            if (!href.startsWith("https://") && !href.startsWith("http://")) {
                link.unwrap();
            }
        }
        for (Element element : document.getAllElements()) {
            for (Attribute attribute : new ArrayList<>(element.attributes().asList())) {
                if (attribute.getKey().startsWith("on") || "style".equals(attribute.getKey())) {
                    element.removeAttr(attribute.getKey());
                }
            }
            inlineStyle(element);
        }
        document.head().empty();
        document.outputSettings().charset(StandardCharsets.UTF_8).prettyPrint(false);
        // Put the feature execution statistics first, ahead of the charts.
        Element statistics = document.getElementById("tablesorter");
        statistics.remove();
        document.body().prependChild(statistics);
        // The service inserts the Bamboo button at this location.
        statistics.after("<div id=\"bamboo-report-link-slot\"></div>");
        System.out.printf("[RAFT-EMAIL] OVERVIEW_RENDERED source=%s inlineImages=%d%n", overview, images.size());
        return new HtmlEmailContent(document.outerHtml(), images);
    }

    private static Map<String, ChartData> readCharts(Document document) throws IOException {
        Map<String, ChartData> charts = new LinkedHashMap<>();
        for (Element script : document.select("script:not([src])")) {
            Matcher matcher = CHART.matcher(script.data());
            while (matcher.find()) {
                JsonNode values = array(matcher.group(1), "data");
                JsonNode labels = array(matcher.group(1), "labels");
                JsonNode colors = array(matcher.group(1), "backgroundColor");
                if (values.isEmpty() || values.size() != labels.size() || values.size() != colors.size()) {
                    throw new IOException("Inconsistent overview chart data: " + matcher.group(2));
                }
                ChartData data = new ChartData();
                for (int i = 0; i < values.size(); i++) {
                    if (!values.get(i).isIntegralNumber() || !values.get(i).canConvertToLong()
                            || values.get(i).longValue() < 0 || !labels.get(i).isTextual()
                            || !colors.get(i).asText().matches("#[0-9A-Fa-f]{6}")) {
                        throw new IOException("Invalid overview chart data: " + matcher.group(2));
                    }
                    data.values.add(values.get(i).longValue());
                    data.labels.add(labels.get(i).textValue());
                    data.colors.add(Color.decode(colors.get(i).textValue()));
                }
                if (charts.putIfAbsent(matcher.group(2), data) != null) {
                    throw new IOException("Duplicate overview chart: " + matcher.group(2));
                }
            }
        }
        return charts;
    }

    private static JsonNode array(String script, String property) throws IOException {
        Matcher matcher = Pattern.compile("\\b" + property + "\\s*:\\s*(\\[[^\\]]*\\])",
                Pattern.DOTALL).matcher(script);
        if (!matcher.find()) {
            throw new IOException("Missing overview chart property: " + property);
        }
        JsonNode node = new ObjectMapper().readTree(matcher.group(1));
        if (!node.isArray()) {
            throw new IOException("Overview chart property must be an array: " + property);
        }
        return node;
    }

    private static void drawChart(Path path, String title, ChartData data) throws IOException {
        BufferedImage image = new BufferedImage(800, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(new Color(0x243746));
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            graphics.drawString(title, 30, 32);
            long total = data.total();
            double angle = 90;
            if (total == 0) {
                graphics.setColor(new Color(0xDDDDDD));
                graphics.fillOval(30, 60, 200, 200);
            }
            for (int i = 0; i < data.values.size(); i++) {
                double extent = total == 0 ? 0 : 360.0 * data.values.get(i) / total;
                graphics.setColor(data.colors.get(i));
                graphics.fill(new Arc2D.Double(30, 60, 200, 200, angle, -extent, Arc2D.PIE));
                angle -= extent;
                graphics.fillRect(275, 73 + i * 36, 16, 16);
                graphics.setColor(new Color(0x243746));
                graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
                graphics.drawString(data.labels.get(i) + ": " + data.values.get(i)
                        + " (" + percentage(data.values.get(i), total) + ")", 302, 87 + i * 36);
            }
            graphics.setColor(Color.WHITE);
            graphics.fillOval(78, 108, 104, 104);
            graphics.setColor(new Color(0x243746));
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
            String count = Long.toString(total);
            graphics.drawString(count, 130 - graphics.getFontMetrics().stringWidth(count) / 2, 170);
        } finally {
            graphics.dispose();
        }
        writePng(image, path);
    }

    private static void writePng(BufferedImage image, Path path) throws IOException {
        if (!ImageIO.write(image, "png", path.toFile())) {
            throw new IOException("PNG encoder is unavailable for email chart: " + path);
        }
    }

    private static String percentage(long value, long total) {
        return String.format(Locale.ROOT, "%.2f%%", total == 0 ? 0.0 : 100.0 * value / total);
    }

    private static void inlineStyle(Element element) {
        String tag = element.normalName();
        String style = "";
        if ("body".equals(tag)) {
            style = "margin:0;padding:16px;font:13px Arial,sans-serif;color:#243746;background:#ffffff;";
        } else if ("table".equals(tag)) {
            element.attr("border", "1").attr("cellpadding", "6").attr("cellspacing", "0");
            style = "border-collapse:collapse;width:100%;margin:12px 0;font:11px Arial,sans-serif;";
        } else if ("td".equals(tag) || "th".equals(tag)) {
            style = "border:1px solid #cccccc;padding:6px;vertical-align:top;";
            String color = "th".equals(tag) ? "#e8eef5" : "#ffffff";
            if (element.hasClass("passed")) color = "#dff0d8";
            else if (element.hasClass("failed")) color = "#f2dede";
            else if (element.hasClass("skipped")) color = "#d9e7ff";
            else if (element.hasClass("pending")) color = "#fff8cc";
            else if (element.hasClass("undefined")) color = "#ffe4c4";
            element.attr("bgcolor", color);
            style += "background-color:" + color + ";";
        } else if ("img".equals(tag)) {
            style = "display:block;max-width:100%;height:auto;border:0;";
        } else if ("div".equals(tag)) {
            style = "display:block;margin:8px 0;";
        } else if ("nav".equals(tag)) {
            style = "display:block;padding:8px 0;border-bottom:1px solid #cccccc;";
        } else if ("a".equals(tag)) {
            style = "color:#145a86;text-decoration:underline;";
        }
        if (!style.isEmpty()) {
            element.attr("style", style);
        }
    }

    private static final class ChartData {
        private final List<Long> values = new ArrayList<>();
        private final List<String> labels = new ArrayList<>();
        private final List<Color> colors = new ArrayList<>();

        long total() {
            long total = 0;
            for (long value : values) {
                total = Math.addExact(total, value);
            }
            return total;
        }
    }
}
