package com.smbc.raft.test.db;

import com.smbc.raft.core.db.SQLManager;
import junit.framework.TestCase;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class SQLManagerTest extends TestCase {

    public void testGINSQL() {
        List<Map<String, String>> params = new ArrayList<>();
        params.add(0, Map.of("Counterparty", "Barclays", "Address", "100LS", "Address Details", "London Office"));
        params.add(1, Map.of("Counterparty", "Barclays", "Address", "200LS", "Address Details", "London Office"));
        params.add(2, Map.of("Counterparty", "Barclays", "Address", "200LS", "Address Details", "EU Office"));

        SQLManager sqlMgr = new SQLManager();
        String query = sqlMgr.prepareQueryFromFile(System.getProperty("user.dir") + "\\src\\test\\data\\Base.sql", params);
        File file = new File(System.getProperty("user.dir") + "\\src\\test\\data\\ExpBase.sql");
        try {
            String expQuery = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            assertEquals(expQuery, query);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
