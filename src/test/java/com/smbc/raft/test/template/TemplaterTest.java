package com.smbc.raft.test.template;

import com.smbc.raft.core.template.TemplateException;
import com.smbc.raft.core.template.TemplateManager;
import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;

import static org.junit.Assert.assertEquals;

public class TemplaterTest {

    @Test
    public void ReturnsPopulatedString() throws TemplateException, IOException {

        String sample = """
                <Common>
                    <TransactionNumber>${TransactionNumber}</TransactionNumber>
                    <TradeDate>${TradeDate}</TradeDate>
                    <Price>${Price}</Price>
                    <TradeAmount>${TradeAmount}</TradeAmount>
                </Common>
                """;
        String expectedOutput = """
                <Common>
                    <TransactionNumber>000009979797979</TransactionNumber>
                    <TradeDate>2024-12-23</TradeDate>
                    <Price>100.34</Price>
                    <TradeAmount>1000000000</TradeAmount>
                </Common>
                """;

        HashMap<String, String> values = new HashMap<>();
        values.put("TransactionNumber", "000009979797979");
        values.put("TradeDate", "2024-12-23");
        values.put("Price", "100.34");
        values.put("TradeAmount", "1000000000");

        TemplateManager template = TemplateManager.getInstance();
        String generatedXML = template.process(values, sample);

        assertEquals(generatedXML, expectedOutput);
    }
}
