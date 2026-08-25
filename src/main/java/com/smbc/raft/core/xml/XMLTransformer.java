package com.smbc.raft.core.xml;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XMLTransformer {

    private final Pattern pattern = Pattern.compile("\\[(.*)\\]");
    private final int indentNumber;
    private final Boolean ignoreDeclaration;
    private Document document;
    private Transformer transformer;

    protected XMLTransformer(XMLTransformerBuilder builder) {
        this.indentNumber = builder.indentNumber;
        this.ignoreDeclaration = builder.ignoreDeclaration;

        if (builder.fieldXPathMapping == null) {
            throw new IllegalArgumentException("The field Xpath mapping can not be null");
        }

        if (builder.rootName == null) {
            throw new IllegalArgumentException("The root name can not be null");
        }

        init(builder.rootName, builder.fieldXPathMapping);
    }

    private void init(String rootName, Map<String, String> fieldXPathMapping) {
        // Start with a blank XML document
        DocumentBuilderFactory documentFactory = DocumentBuilderFactory.newInstance();
        DocumentBuilder documentBuilder;

        HashMap<String, Element> xpathElements = new HashMap<>();

        try {
            documentBuilder = documentFactory.newDocumentBuilder();
        } catch (ParserConfigurationException e) {
            throw new RuntimeException(e);
        }

        document = documentBuilder.newDocument();

        // Populate root element
        if (rootName != null) {
            Element rootElement = document.createElement(rootName);
            document.appendChild(rootElement);
            // Add root element at the depth 0
            xpathElements.put(rootName, rootElement);
        }

        // Loop through each rows in the Xpath mapping/value combination to create XML document tree.
        for (Map.Entry<String, String> entry : fieldXPathMapping.entrySet()) {
            String[] partsOfXPath = entry.getKey().split("/");

            // Traverse through the given xpath to check if the levels has been populated
            for (int level = 1; level <= partsOfXPath.length; level++) {
                String xpath = String.join("/", Arrays.copyOfRange(partsOfXPath, 0, level));

                // Check if the element with xpath has been populated, if not add a new child element
                if (xpathElements.get(xpath) == null) {
                    String nodeValue = null;
                    String xpathParent;

                    if (level == partsOfXPath.length) {
                        nodeValue = entry.getValue();
                    }
                    if (level == 1) {
                        xpathParent = rootName;
                    } else {
                        xpathParent = String.join("/", Arrays.copyOfRange(partsOfXPath, 0, level - 1));
                    }

                    // Add a new child element and link it to the parent element
                    xpathElements.put(xpath, addChildElement(xpathElements.get(xpathParent), partsOfXPath[level - 1], nodeValue));
                }
            }
        }
    }

    private Element addChildElement(Element parentElement, String xpathNode, String dataValue) {
        Matcher matcher = pattern.matcher(xpathNode);
        String xpathCondition = "";

        if (matcher.find()) {
            String conditionInBracket = matcher.group();
            xpathNode = xpathNode.replace(conditionInBracket, "");
            xpathCondition = conditionInBracket.substring(1, conditionInBracket.length() - 1);
        }

        Element childElement = document.createElement(xpathNode);

        if (xpathCondition.contains("=")) {
            String[] xpathConditionValues = xpathCondition.split("=");
            Element subElement = document.createElement(xpathConditionValues[0]);
            subElement.setTextContent(xpathConditionValues[1].replaceAll("'", ""));
            childElement.appendChild(subElement);
        }

        if (dataValue != null) {
            childElement.setTextContent(dataValue);
        }

        parentElement.appendChild(childElement);
        return childElement;
    }

    private Transformer getTransformer() {
        if (transformer == null) {
            TransformerFactory transformerFactory = TransformerFactory.newInstance();
            transformerFactory.setAttribute("indent-number", indentNumber);
            try {
                transformer = transformerFactory.newTransformer();
            } catch (TransformerConfigurationException e) {
                throw new RuntimeException(e);
            }

            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, ignoreDeclaration ? "yes" : "no");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        }
        return transformer;
    }

    public String asString() {
        Writer out = new StringWriter();
        try {
            getTransformer().transform(new DOMSource(document), new StreamResult(out));
        } catch (TransformerException e) {
            throw new RuntimeException(e);
        }

        return out.toString();
    }
}
