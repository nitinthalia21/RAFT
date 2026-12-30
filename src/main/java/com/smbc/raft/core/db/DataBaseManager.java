package com.smbc.raft.core.db;

import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.data.transformer.DataTransformer;
import com.smbc.raft.steps.Hooks;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import io.cucumber.datatable.TableDiffException;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

public class DataBaseManager {
    private static final Map<String, DataBaseManager> instances = new HashMap<>();
    private final Connection conn;
    private final String server;
    private final String database;

    private static final DataTableTypeRegistry registry = new DataTableTypeRegistry(Locale.ENGLISH);
    private static final DataTable.TableConverter tableConverter = new DataTableTypeRegistryTableConverter(registry);

    private DataBaseManager(String server, String dbName) {
        try {
            this.server = server;
            this.database = dbName;
            this.conn = this.getDataSource(server, dbName).getConnection();
        } catch (SQLException e) {
            Hooks.getScenario().log("Could not connect to DataBase : " + server);
            throw new RuntimeException(e);
        }
    }

    private DataSource getDataSource(String server, String dbName) {
        HikariConfig config = new HikariConfig();
        config.setMaximumPoolSize(10);
        config.setDataSourceClassName("com.microsoft.sqlserver.jdbc.SQLServerDataSource");
        config.addDataSourceProperty("serverName", server);
        config.addDataSourceProperty("databaseName", dbName);
        config.addDataSourceProperty("trustServerCertificate", true);
        config.addDataSourceProperty("integratedSecurity", true);
        return new HikariDataSource(config);
    }

    public static DataBaseManager connect(String identifier) {
        RunConfig runConfig = RunConfig.getInstance();
        String server = runConfig.getProperty("Database." + identifier + ".Host");
        String dbName = runConfig.getProperty("Database." + identifier + ".DBName");
        if (instances.get(server + "." + dbName) == null) {
            DataBaseManager DbObj = new DataBaseManager(server, dbName);
            instances.put(server + "." + dbName, DbObj);
        }
        return instances.get(server + "." + dbName);
    }

    public List<Map<String, String>> runQuery(String query) {
        /*
          This method will query DataBase and return results in a list of Maps.
        */
        return queryOutput(query).asMaps();
    }

    public DataTable queryOutput(String query) {
        List<List<String>> sqlOutput = new ArrayList<>();
        /*
          This method will query DataBase and return results in a list of Maps.
        */
        Statement sqlStatement;
        try {
            sqlStatement = conn.createStatement();
            ResultSet sqlResultSet = sqlStatement.executeQuery(query);
            ResultSetMetaData rsmd = sqlResultSet.getMetaData();
            List<String> columns = new ArrayList<>();
            for (int i = 1; i <= rsmd.getColumnCount(); i++) {
                String name = rsmd.getColumnName(i);
                columns.add(name);
            }
            sqlOutput.add(columns);
            while (sqlResultSet.next()) {
                List<String> row = new ArrayList<>();
                for (String column : columns) {
                    row.add(sqlResultSet.getString(column));
                }
                sqlOutput.add(row);
            }
            sqlResultSet.close();
            sqlStatement.close();
            return DataTable.create(sqlOutput, tableConverter);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }
}
