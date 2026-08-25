package com.smbc.raft.core.db;

import com.smbc.raft.core.config.RunConfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages a JDBC connection to one of the framework's configured databases (e.g. "GIN", "SUMO")
 * and executes SQL against it.
 * <p>
 * Connection details for an {@code identifier} are resolved from run configuration properties
 * of the form {@code Databases.<identifier>.Url}, {@code Databases.<identifier>.Username} and
 * {@code Databases.<identifier>.Password}.
 */
public class DataBaseManager {

    private final String identifier;
    private Connection connection;

    private DataBaseManager(String identifier) {
        this.identifier = identifier;
    }

    /**
     * Opens (or reuses) a connection to the database registered under {@code identifier}.
     */
    public static DataBaseManager connect(String identifier) {
        DataBaseManager manager = new DataBaseManager(identifier);
        manager.open();
        return manager;
    }

    private void open() {
        RunConfig config = RunConfig.getInstance();
        String url = config.getProperty("Databases." + identifier + ".Url");
        String user = config.getProperty("Databases." + identifier + ".Username");
        String password = config.getProperty("Databases." + identifier + ".Password");
        try {
            this.connection = DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to connect to database '" + identifier + "'", e);
        }
    }

    /**
     * Runs {@code sql} and returns each row as an ordered column-name/value map.
     */
    public List<Map<String, String>> runQuery(String sql) {
        List<Map<String, String>> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            ResultSetMetaData meta = resultSet.getMetaData();
            int columnCount = meta.getColumnCount();

            while (resultSet.next()) {
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    Object value = resultSet.getObject(i);
                    row.put(meta.getColumnLabel(i), value == null ? null : value.toString());
                }
                rows.add(row);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Unable to run query against database '" + identifier + "'", e);
        }
        return rows;
    }

    public void disconnect() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Unable to close connection to database '" + identifier + "'", e);
        }
    }

    public Connection getConnection() {
        return connection;
    }
}
