package com.smbc.raft.core.xml;

import com.smbc.raft.steps.Hooks;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

public class XMLCompare {

    public ArrayList<ArrayList<String>> getDifferences() { return differences; }

    public void printDifferences() {
        for (var diff : differences) {
            Hooks.getScenario().log("Differences are : " + diff);
        }
    }

    private ArrayList<ArrayList<String>> differences = new ArrayList<>();

    public void setIgnoreXpaths(ArrayList<String> ignoreXpaths) { this.ignoreXpaths = ignoreXpaths; }

    private ArrayList<String> ignoreXpaths = new ArrayList<>();

    public boolean findXMLDifferences(String xml1, String xml2) {

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setIgnoringComments(true);
        factory.setIgnoringElementContentWhitespace(true);

        DocumentBuilder builder = null;
        try {
            builder = factory.newDocumentBuilder();
        } catch (ParserConfigurationException e) {
            throw new RuntimeException(e);
        }

        InputSource is1 = new InputSource(new StringReader(xml1));
        Document doc1 = null;
        try {
            doc1 = builder.parse(is1);
        } catch (SAXException e) {
            throw new RuntimeException(e);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        InputSource is2 = new InputSource(new StringReader(xml2));
        Document doc2 = null;
        try {
            doc2 = builder.parse(is2);
        } catch (SAXException e) {
            throw new RuntimeException(e);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        compareElements(doc1.getDocumentElement(), doc2.getDocumentElement());

        if (this.differences.size() > 0) {
            return false;
        } else {
            return true;
        }
    }

    private void compareElements(Element e1, Element e2) {
        // Compare tag names
        if (!e1.getTagName().equals(e2.getTagName())) {
            System.out.println("Tag name differs: " + e1.getTagName() + " vs " + e2.getTagName());
            return;
        }

        // Compare attributes
        NamedNodeMap attrs1 = e1.getAttributes();
        NamedNodeMap attrs2 = e2.getAttributes();
        for (int i = 0; i < attrs1.getLength(); i++) {
            Node attr = attrs1.item(i);
            String name = attr.getNodeName();
            String value1 = attr.getNodeValue();
            Node otherAttr = attrs2.getNamedItem(name);
            if (otherAttr == null) {
                System.out.println("Missing attribute '" + name + "' in <" + e2.getTagName() + ">");
            } else if (!otherAttr.getNodeValue().equals(value1)) {
                System.out.println("Attribute value differs for '" + name + "' in <" + e1.getTagName() + ">: " +
                        value1 + " vs " + otherAttr.getNodeValue());
            }
        }

        // Compare immediate text (not children)
        String text1 = getImmediateText(e1);
        String text2 = getImmediateText(e2);
        String currentXpath = getXPath(e1);
        if (!text1.equals(text2)) {
            // we need to check if elements have been moved under same parent node.
            boolean changedPosition = false;
            Iterator<ArrayList<String>> iterator = differences.iterator();
            while (iterator.hasNext()) {
                List<String> currentDiff = iterator.next();
                if (currentDiff.get(0).equals(currentXpath) &&
                        currentDiff.get(2).equals(text1) &&
                        currentDiff.get(1).equals(text2)) {
                    changedPosition = true;
                    iterator.remove(); // Safe removal
                }
            }

            if (changedPosition == false && !ignoreXpaths.contains(currentXpath)) {
                if (text1.contains("##IGNORE##") || text2.contains("##IGNORE##")) {
                    Hooks.getScenario().log("Ignoring text : " + text1 + " in element : " + getXPath(e1));
                    Hooks.getScenario().log("Ignoring text : " + text2 + " in element : " + getXPath(e2));
                } else {
                    differences.add(new ArrayList<>(List.of(getXPath(e1), text1, text2)));
                }
            }
        }

        // Compare children ignoring order
        List<Element> children1 = getChildElements(e1);
        List<Element> children2 = getChildElements(e2);
        for (Element child1 : children1) {
            Optional<Element> match = children2.stream()
                    .filter(c -> c.getTagName().equals(child1.getTagName()))
                    .findFirst();
            if (match.isPresent()) {
                compareElements(child1, match.get());
                children2.remove(match.get());
            } else {
                differences.add(new ArrayList<>(List.of(currentXpath, child1.getTagName(), e2.getTagName())));
            }
        }
    }

    private String getXPath(Element element) {
        StringBuilder path = new StringBuilder();
        Node current = element;

        while (current != null && current.getNodeType() == Node.ELEMENT_NODE) {
            String name = current.getNodeName();

            // Find position among siblings with same name
            int index = 1;
            Node sibling = current.getPreviousSibling();
            while (sibling != null) {
                if (sibling.getNodeType() == Node.ELEMENT_NODE && sibling.getNodeName().equals(name)) {
                    index++;
                }
                sibling = sibling.getPreviousSibling();
            }

            path.insert(0, "/" + name + "[" + index + "]");
            current = current.getParentNode();
        }

        return path.toString().replaceAll("\\[\\d+\\]", "");
    }

    // Helper to get only immediate text of an element
    private String getImmediateText(Element element) {
        StringBuilder sb = new StringBuilder();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.TEXT_NODE) {
                sb.append(node.getTextContent().trim());
            }
        }
        return sb.toString();
    }

    private List<Element> getChildElements(Element parent) {
        List<Element> elements = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element) {
                elements.add((Element) nodes.item(i));
            }
        }
        return elements;
    }
}
