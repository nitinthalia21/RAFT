package com.smbc.raft.test.db;

import com.smbc.raft.core.db.DataBaseManager;
import junit.framework.TestCase;

import java.util.List;
import java.util.Map;

public class DatabaseManagerTest extends TestCase {

    public void testGINDBConnection(){
        System.out.println("Connecting to GIN DB...");
        DataBaseManager dbObj = DataBaseManager.connect("GIN");
        List<Map<String, String>> results = dbObj.runQuery("SELECT TOP 1 EntityType from MessageStore.OutboundMessage");
        assertEquals ("First row from the table should be returned. ", results.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results);

        DataBaseManager dbObj1 = DataBaseManager.connect("GIN");
        List<Map<String, String>> results1 = dbObj1.runQuery("SELECT TOP 1 EntityType from MessageStore.OutboundMessage");
        assertEquals ("First row from the table should be returned. ", results1.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results1);

        DataBaseManager dbObj2 = DataBaseManager.connect("GIN");
        List<Map<String, String>> results2 = dbObj2.runQuery("SELECT TOP 1 EntityType from MessageStore.OutboundMessage");
        assertEquals ("First row from the table should be returned. ", results2.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results2);

        DataBaseManager dbObj3 = DataBaseManager.connect("GIN");
        List<Map<String, String>> results3 = dbObj3.runQuery("SELECT TOP 1 EntityType from MessageStore.OutboundMessage");
        assertEquals ("First row from the table should be returned. ", results3.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results3);

        System.out.println("Connecting to SUMO DB...");
        DataBaseManager dbObj4 = DataBaseManager.connect("SUMO");
        List<Map<String, String>> results4 = dbObj4.runQuery("SELECT TOP 1 FixMessageType  from ULLINK.UllinkFixMessage");
        assertEquals ("First row from the table should be returned. ", results4.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results4);
    }

    public void testSUMODBConnection(){
        System.out.println("Connecting to SUMO DB...");
        DataBaseManager dbObj = DataBaseManager.connect("SUMO");
        List<Map<String, String>> results = dbObj.runQuery("SELECT TOP 1 FixMessageType  from ULLINK.UllinkFixMessage");
        assertEquals ("First row from the table should be returned. ", results.size(), 1);
        System.out.println("Test can connect and run query on database. : " + results);
    }
}
