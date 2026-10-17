package com.smbc.raft.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.apache.commons.configuration2.ConfigurationConverter;
import org.apache.commons.configuration2.JSONConfiguration;
import org.apache.commons.configuration2.XMLConfiguration;
import org.apache.commons.configuration2.builder.FileBasedConfigurationBuilder;
import org.apache.commons.configuration2.builder.fluent.Configurations;
import org.apache.commons.configuration2.builder.fluent.Parameters;
import org.apache.commons.configuration2.ex.ConfigurationException;

import java.io.File;
import java.io.IOException;
import java.util.Properties;

/**
 * Base configuration object shared by {@link RunConfig} and {@link ProfileConfig}.
 * <p>
 * Backs onto Apache Commons Configuration2, supporting either an XML or a JSON
 * (see {@link JSONConfiguration}) source file depending on {@code configLocation}'s extension.
 */
class BaseConfig {

    private String configLocation;
    XMLConfiguration xmlConfig;
    JSONConfiguration jsonConfig;

    FileBasedConfigurationBuilder<XMLConfiguration> xmlBuilder;
    FileBasedConfigurationBuilder<JSONConfiguration> jsonBuilder;

    protected BaseConfig() {
    }

    protected void readConfig(String configPath) {
        configLocation = configPath;
        Parameters params = new Parameters();
        if (configLocation.endsWith("xml")) {
            xmlBuilder = new FileBasedConfigurationBuilder<>(XMLConfiguration.class)
                    .configure(params.xml()
                            .setFileName(configLocation));
            try {
                xmlConfig = xmlBuilder.getConfiguration();
            } catch (ConfigurationException e) {
                throw new RuntimeException("Unable to read configuration file : " + configLocation, e);
            }
        } else if (configLocation.endsWith("json")) {
            Configurations configs = new Configurations();
            jsonBuilder = configs.fileBasedBuilder(JSONConfiguration.class, configLocation);
            try {
                jsonConfig = jsonBuilder.getConfiguration();
            } catch (ConfigurationException e) {
                throw new RuntimeException("Unable to read configuration file : " + configLocation, e);
            }
        }
    }

    public String getProperty(String property) {
        String propertyValue = null;
        if (xmlConfig != null) {
            propertyValue = xmlConfig.getString(property);
        } else if (jsonConfig != null) {
            propertyValue = jsonConfig.getString(property);
        }
        return propertyValue;
    }

    public void addProperty(String property, String propertyValue) {
        if (xmlConfig != null) {
            xmlConfig.setProperty(property, propertyValue);
        } else if (jsonConfig != null) {
            jsonConfig.setProperty(property, propertyValue);
        }
    }

    public void saveProperties() {
        if (xmlConfig != null) {
            try {
                xmlBuilder.save();
            } catch (ConfigurationException e) {
                throw new RuntimeException(e);
            }
        } else if (jsonConfig != null) {
            try {
                jsonBuilder.save();
                // Read the file and store the JSON in pretty format
                ObjectMapper mapper = new ObjectMapper();
                mapper.enable(SerializationFeature.INDENT_OUTPUT);
                Object json = mapper.readValue(new File(configLocation), Object.class);
                mapper.writeValue(new File(configLocation), json);
            } catch (ConfigurationException | IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public Properties getJSONProperties() {
        Properties commonsProperties;
        try {
            commonsProperties = ConfigurationConverter.getProperties(jsonBuilder.getConfiguration());
        } catch (ConfigurationException e) {
            throw new RuntimeException(e);
        }
        return commonsProperties;
    }
}
