package com.smbc.raft.test.xml;

//test

import com.smbc.raft.core.xml.XMLTransformer;
import com.smbc.raft.core.xml.XMLTransformerBuilder;
import com.smbc.raft.steps.Hooks;
import junit.framework.TestCase;

import java.util.LinkedHashMap;
import java.util.Map;

public class XMLTransformerBuilderTest extends TestCase {

//      <BloombergFirmID>1054</BloombergFirmID>
//  <TransactionNumber>{Transaction Reference}</TransactionNumber>
//      <SecurityIdentifierFlag>8</SecurityIdentifierFlag>

    public void testBBG() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("Common/BloombergFirmID", "1054");
        mappings.put("Common/TransactionNumber", "TRAD1201281028");
        mappings.put("Common/SecurityIdentifierFlag", "8");

        XMLTransformerBuilder xmlBuilder = new XMLTransformerBuilder().withRoot("Tradefeed");

        XMLTransformer xmlBasic = xmlBuilder
                .withXPathMapping(mappings)
                .build();

        Hooks.getScenario().log(xmlBasic.asString());
    }

    public void testBasic() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("TradeDate", "2022-12-08");
        mappings.put("ValueDate", "2022-12-09");

        XMLTransformerBuilder xmlBuilder = new XMLTransformerBuilder().withRoot("Transaction");

        XMLTransformer xmlBasic = xmlBuilder
                .withXPathMapping(mappings)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "    <TradeDate>2022-12-08</TradeDate>\r\n" +
                "    <ValueDate>2022-12-09</ValueDate>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());

        mappings.clear();
        mappings.put("Date[1]/Date", "2022-12-08");
        mappings.put("Date[1]/DateTime", "13:21:00");
        mappings.put("Date[2]/Date", "2022-12-09");
        mappings.put("Date[2]/DateTime", "14:51:00");

        xmlBasic = xmlBuilder.withXPathMapping(mappings)
                .build();

        expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "    <Date>\r\n" +
                "        <Date>2022-12-08</Date>\r\n" +
                "        <DateTime>13:21:00</DateTime>\r\n" +
                "    </Date>\r\n" +
                "    <Date>\r\n" +
                "        <Date>2022-12-09</Date>\r\n" +
                "        <DateTime>14:51:00</DateTime>\r\n" +
                "    </Date>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testParentWithTwoVariables() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("FinancingTransactionEvent/EventDate", "2019-05-20");
        mappings.put("FinancingTransactionEvent/EventReference", "MAY20AMD20E");
        mappings.put("FinancingTransactionEvent2/TEST/EventReference", "MAY20AMD20C");
        mappings.put("FinancingTransactionEvent2/TEST1[Type='XYZ']/ABC/A", "A");
        mappings.put("FinancingTransactionEvent2/TEST1[Type='XYZ']/ABC/B", "B");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "    <FinancingTransactionEvent>\r\n" +
                "        <EventDate>2019-05-20</EventDate>\r\n" +
                "        <EventReference>MAY20AMD20E</EventReference>\r\n" +
                "    </FinancingTransactionEvent>\r\n" +
                "    <FinancingTransactionEvent2>\r\n" +
                "        <TEST>\r\n" +
                "            <EventReference>MAY20AMD20C</EventReference>\r\n" +
                "        </TEST>\r\n" +
                "        <TEST1>\r\n" +
                "            <Type>XYZ</Type>\r\n" +
                "            <ABC>\r\n" +
                "                <A>A</A>\r\n" +
                "                <B>B</B>\r\n" +
                "            </ABC>\r\n" +
                "        </TEST1>\r\n" +
                "    </FinancingTransactionEvent2>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXmlTransformerUsingNumberIndexes() {

        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("Date[1]/Date", "2022-12-08");
        mappings.put("Date[1]/DateTime", "13:21:00");
        mappings.put("Date[2]/Date", "2022-12-09");
        mappings.put("Date[2]/DateTime", "14:51:00");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "    <Date>\r\n" +
                "        <Date>2022-12-08</Date>\r\n" +
                "        <DateTime>13:21:00</DateTime>\r\n" +
                "    </Date>\r\n" +
                "    <Date>\r\n" +
                "        <Date>2022-12-09</Date>\r\n" +
                "        <DateTime>14:51:00</DateTime>\r\n" +
                "    </Date>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXmlNamedTags() {

        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("Date[Type='TDAT']/Date", "2022-12-08");
        mappings.put("Date[Type='TDAT']/DateTime", "13:21:00");
        mappings.put("Date[Type='VDAT']/Date", "2022-12-09");
        mappings.put("Date[Type='VDAT']/DateTime", "14:21:00");
        mappings.put("Driver[Driver='TSET']/Code", "SCOP");
        mappings.put("Driver[Driver='NSET']/Code", "NET");
        mappings.put("Driver[c:Type='NORD']/Driver", "NORD Value");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .withIndentNumber(2)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "  <Date>\r\n" +
                "    <Type>TDAT</Type>\r\n" +
                "    <Date>2022-12-08</Date>\r\n" +
                "    <DateTime>13:21:00</DateTime>\r\n" +
                "  </Date>\r\n" +
                "  <Date>\r\n" +
                "    <Type>VDAT</Type>\r\n" +
                "    <Date>2022-12-09</Date>\r\n" +
                "    <DateTime>14:21:00</DateTime>\r\n" +
                "  </Date>\r\n" +
                "  <Driver>\r\n" +
                "    <Driver>TSET</Driver>\r\n" +
                "    <Code>SCOP</Code>\r\n" +
                "  </Driver>\r\n" +
                "  <Driver>\r\n" +
                "    <Driver>NSET</Driver>\r\n" +
                "    <Code>NET</Code>\r\n" +
                "  </Driver>\r\n" +
                "  <Driver>\r\n" +
                "    <c:Type>NORD</c:Type>\r\n" +
                "    <Driver>NORD Value</Driver>\r\n" +
                "  </Driver>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXMLCreateTagParties() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();
        mappings.put("Party[c:Type='COMP']/Reference[c:Type='INT']/c:Value", "UK Broker Dealer");
        mappings.put("Party[c:Type='PBK']/Reference[c:Type='INT']/c:Value", "VEERUBK01");
        mappings.put("Instrument[c:Type='PINS']/Reference[c:Type='INT']/c:Value", "PRIMARY");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .withIndentNumber(2)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "  <Party>\r\n" +
                "    <c:Type>COMP</c:Type>\r\n" +
                "    <Reference>\r\n" +
                "      <c:Type>INT</c:Type>\r\n" +
                "      <c:Value>UK Broker Dealer</c:Value>\r\n" +
                "    </Reference>\r\n" +
                "  </Party>\r\n" +
                "  <Party>\r\n" +
                "    <c:Type>PBK</c:Type>\r\n" +
                "    <Reference>\r\n" +
                "      <c:Type>INT</c:Type>\r\n" +
                "      <c:Value>VEERUBK01</c:Value>\r\n" +
                "    </Reference>\r\n" +
                "  </Party>\r\n" +
                "  <Instrument>\r\n" +
                "    <c:Type>PINS</c:Type>\r\n" +
                "    <Reference>\r\n" +
                "      <c:Type>INT</c:Type>\r\n" +
                "      <c:Value>PRIMARY</c:Value>\r\n" +
                "    </Reference>\r\n" +
                "  </Instrument>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXmlCreateTagDateTime() {

        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();
        mappings.put("Date[Type='TDAT']/Date", "2022-12-08");
        mappings.put("Date[Type='TDAT']/DateTime", "13:21:00");
        mappings.put("Date[Type='VDAT']/Date", "2022-12-09");
        mappings.put("Date[Type='VDAT']/DateTime", "14:21:00");
        mappings.put("Driver[Driver='TSET']/Code", "SCOP");
        mappings.put("Driver[Driver='NSET']/Code", "NET");
        mappings.put("NoXpath1/Code", "XYZ");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .withIndentNumber(2)
                .withIgnoreDeclaration(true)
                .build();

        String expected = "<Transaction>\r\n" +
                "  <Date>\r\n" +
                "    <Type>TDAT</Type>\r\n" +
                "    <Date>2022-12-08</Date>\r\n" +
                "    <DateTime>13:21:00</DateTime>\r\n" +
                "  </Date>\r\n" +
                "  <Date>\r\n" +
                "    <Type>VDAT</Type>\r\n" +
                "    <Date>2022-12-09</Date>\r\n" +
                "    <DateTime>14:21:00</DateTime>\r\n" +
                "  </Date>\r\n" +
                "  <Driver>\r\n" +
                "    <Driver>TSET</Driver>\r\n" +
                "    <Code>SCOP</Code>\r\n" +
                "  </Driver>\r\n" +
                "  <Driver>\r\n" +
                "    <Driver>NSET</Driver>\r\n" +
                "    <Code>NET</Code>\r\n" +
                "  </Driver>\r\n" +
                "  <NoXpath1>\r\n" +
                "    <Code>XYZ</Code>\r\n" +
                "  </NoXpath1>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXmlCreateTagFinancingTags() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();
        mappings.put("FinancingTransactionEvent[Type='OPEN']/EventDate", "2022-12-08");
        mappings.put("FinancingTransactionEvent[Type='OPEN']/EventReference", "MyEventReference");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .withIndentNumber(2)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "  <FinancingTransactionEvent>\r\n" +
                "    <Type>OPEN</Type>\r\n" +
                "    <EventDate>2022-12-08</EventDate>\r\n" +
                "    <EventReference>MyEventReference</EventReference>\r\n" +
                "  </FinancingTransactionEvent>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testXmlCreateInstrumentTags() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();

        mappings.put("Instrument[c:Type='PINS']/Reference[c:Type='INT']/c:Value", "INSTR");
        mappings.put("Instrument[c:Type='PINS']/Quantity", "123");
        mappings.put("Instrument[c:Type='SINS']/Reference[c:Type='ISO']/c:Value", "EUR");
        mappings.put("Instrument[c:Type='SINS']/Quantity", "223.00");

        XMLTransformer xmlBasic = new XMLTransformerBuilder()
                .withRoot("Transaction")
                .withXPathMapping(mappings)
                .withIndentNumber(2)
                .build();

        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\r\n" +
                "<Transaction>\r\n" +
                "  <Instrument>\r\n" +
                "    <c:Type>PINS</c:Type>\r\n" +
                "    <Reference>\r\n" +
                "      <c:Type>INT</c:Type>\r\n" +
                "      <c:Value>INSTR</c:Value>\r\n" +
                "    </Reference>\r\n" +
                "    <Quantity>123</Quantity>\r\n" +
                "  </Instrument>\r\n" +
                "  <Instrument>\r\n" +
                "    <c:Type>SINS</c:Type>\r\n" +
                "    <Reference>\r\n" +
                "      <c:Type>ISO</c:Type>\r\n" +
                "      <c:Value>EUR</c:Value>\r\n" +
                "    </Reference>\r\n" +
                "    <Quantity>223.00</Quantity>\r\n" +
                "  </Instrument>\r\n" +
                "</Transaction>\r\n";

        assertEquals(expected, xmlBasic.asString());
    }

    public void testNullXpathMapping() {
        try {
            new XMLTransformerBuilder()
                    .withRoot("Transaction")
                    .withIndentNumber(2)
                    .build();

            fail("The XML Transformer must raise exception when the Xpath mapping has not been supplied.");

        } catch (IllegalArgumentException exception) {
            assertEquals("The field Xpath mapping can not be null", exception.getMessage());
        }
    }

    public void testNullRootName() {
        Map<String, String> mappings;
        mappings = new LinkedHashMap<>();
        mappings.put("FinancingTransactionEvent[Type='OPEN']/EventDate", "2022-12-08");
        mappings.put("FinancingTransactionEvent[Type='OPEN']/EventReference", "MyEventReference");

        try {
            new XMLTransformerBuilder()
                    .withXPathMapping(mappings)
                    .withIndentNumber(2)
                    .build();

            fail("The XML Transformer must raise exception when the root element has not been supplied.");

        } catch (IllegalArgumentException exception) {
            assertEquals("The root name can not be null", exception.getMessage());
        }
    }
}
