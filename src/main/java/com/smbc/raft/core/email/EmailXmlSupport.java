package com.smbc.raft.core.email;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;

/** Hardened (XXE-safe) parsing helpers for the email XML files. */
final class EmailXmlSupport {

    private EmailXmlSupport() {
    }

    static Element readRoot(String resource) {
        if (resource == null || resource.isBlank()) {
            throw new IllegalArgumentException("Email configuration resource cannot be blank");
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = EmailXmlSupport.class.getClassLoader();
        }
        try (InputStream input = loader.getResourceAsStream(resource.replace('\\', '/'))) {
            if (input == null) {
                throw new IllegalArgumentException("Email configuration resource not found: " + resource);
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(input).getDocumentElement();
        } catch (IOException | SAXException | ParserConfigurationException exception) {
            throw new IllegalStateException("Unable to read email configuration: " + resource, exception);
        }
    }

    static String requiredText(Element root, String tag) {
        String value = optionalText(root, tag);
        if (value == null) {
            throw new IllegalArgumentException("Email configuration requires " + tag);
        }
        return value;
    }

    static String optionalText(Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        if (nodes.getLength() != 1) {
            throw new IllegalArgumentException("Duplicate email configuration element: " + tag);
        }
        String value = nodes.item(0).getTextContent().trim();
        return value.isEmpty() ? null : value;
    }

    static boolean requiredBoolean(Element root, String tag) {
        String value = requiredText(root, tag);
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("Email configuration " + tag + " must be true or false");
        }
        return Boolean.parseBoolean(value);
    }

    static int optionalPositiveInt(Element root, String tag, int defaultValue) {
        String value = optionalText(root, tag);
        if (value == null) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Email configuration " + tag + " must be a positive integer",
                    exception);
        }
        throw new IllegalArgumentException("Email configuration " + tag + " must be a positive integer");
    }
}
