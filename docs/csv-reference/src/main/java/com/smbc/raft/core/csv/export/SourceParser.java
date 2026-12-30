package com.smbc.raft.core.csv.export;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.smbc.raft.core.csv.CSVException;
import com.smbc.raft.core.csv.CSVException.ErrorCode;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** .json and .xml files -> plain Maps, Lists and values. Both are read fully into memory. */
final class SourceParser {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)   // 1500.50 stays 1500.50
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)       // duplicate keys = error
            .build();

    private static final XMLInputFactory XML = secureXmlFactory();

    private SourceParser() {
    }

    static Object parseJson(Path file, ExportOptions o) {
        checkSize(file, o);
        try (InputStream in = Files.newInputStream(file)) {             // encoding auto-detected
            return JSON.readValue(in, Object.class);
        } catch (JsonProcessingException e) {
            throw new CSVException(ErrorCode.PARSE_ERROR, "Invalid JSON in " + file
                    + where(e.getLocation()) + ": " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Cannot read " + file, e);
        }
    }

    /** Returns the content of the root element, so record paths start below the root. */
    static Object parseXml(Path file, ExportOptions o) {
        checkSize(file, o);
        try (InputStream in = Files.newInputStream(file)) {             // honours <?xml encoding?>
            XMLStreamReader xml = XML.createXMLStreamReader(in);
            try {
                while (xml.hasNext()) {
                    if (xml.next() == XMLStreamConstants.START_ELEMENT) {
                        return readElement(xml, o, 1);
                    }
                }
                throw new CSVException(ErrorCode.PARSE_ERROR, "XML has no root element: " + file);
            } finally {
                xml.close();
            }
        } catch (XMLStreamException e) {
            String line = e.getLocation() == null ? "" : " at line " + e.getLocation().getLineNumber();
            throw new CSVException(ErrorCode.PARSE_ERROR,
                    "Invalid XML in " + file + line + ": " + e.getMessage(), e);
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Cannot read " + file, e);
        }
    }

    private static XMLInputFactory secureXmlFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);                 // blocks XXE
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        return factory;
    }

    /** Cursor is on START_ELEMENT; returns a String (leaf) or a Map; ends on END_ELEMENT. */
    private static Object readElement(XMLStreamReader xml, ExportOptions o, int depth)
            throws XMLStreamException {
        if (depth > o.getMaxXmlDepth()) {
            throw new CSVException(ErrorCode.PARSE_ERROR,
                    "XML is nested deeper than maxXmlDepth=" + o.getMaxXmlDepth());
        }
        Map<String, Object> node = new LinkedHashMap<>();
        for (int i = 0; i < xml.getAttributeCount(); i++) {
            String name = qualified(xml.getAttributePrefix(i), xml.getAttributeLocalName(i));
            node.put(o.getAttributePrefix() + name, xml.getAttributeValue(i));
        }
        StringBuilder text = new StringBuilder();
        while (true) {
            int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                String name = qualified(xml.getPrefix(), xml.getLocalName());
                addChild(node, name, readElement(xml, o, depth + 1), o);
            } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                text.append(xml.getText());
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                break;
            }
        }
        if (node.isEmpty()) {
            return text.toString();                                     // leaf text kept exactly
        }
        if (!text.toString().isBlank()) {
            node.put(o.getTextKey(), text.toString().trim());
        }
        return node;
    }

    /** ns:id and other:id stay separate columns instead of silently merging. */
    private static String qualified(String prefix, String local) {
        return prefix == null || prefix.isEmpty() ? local : prefix + ":" + local;
    }

    @SuppressWarnings("unchecked")
    private static void addChild(Map<String, Object> node, String name, Object child,
                                 ExportOptions o) {
        Object existing = node.get(name);
        if (existing == null) {
            node.put(name, o.getForceList().contains(name) ? new ArrayList<>(List.of(child)) : child);
        } else if (existing instanceof List) {                          // only created here
            ((List<Object>) existing).add(child);
        } else {
            List<Object> repeated = new ArrayList<>();
            repeated.add(existing);
            repeated.add(child);
            node.put(name, repeated);
        }
    }

    private static void checkSize(Path file, ExportOptions o) {
        try {
            long limit = o.getMaxInputMegabytes() * 1_000_000L;
            if (Files.size(file) > limit) {
                throw new CSVException(ErrorCode.INVALID_INPUT, file + " is larger than "
                        + o.getMaxInputMegabytes() + " MB (maxInputMegabytes)");
            }
        } catch (IOException e) {
            throw new CSVException(ErrorCode.READ_ERROR, "Cannot read " + file, e);
        }
    }

    private static String where(JsonLocation location) {
        return location == null ? ""
                : " at line " + location.getLineNr() + ", column " + location.getColumnNr();
    }
}
