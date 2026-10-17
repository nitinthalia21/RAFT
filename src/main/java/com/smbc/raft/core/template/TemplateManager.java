package com.smbc.raft.core.template;

import com.smbc.raft.core.helper.FileUtils;
import com.smbc.raft.steps.Hooks;
import freemarker.cache.TemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.DefaultObjectWrapper;
import freemarker.template.Template;
import freemarker.template.TemplateException;

import java.io.*;
import java.util.HashMap;
import java.util.Map;

public class TemplateManager {


    private static TemplateManager templateManager = null;
    private Configuration cfg;
    private String templatePath;

    private String fileOutputPath = null;
    private FileUtils fUtils;

    public void setFileOutputPath(String fileOutputPath) {
        Hooks.getScenario().log("Saving file : " + fileOutputPath);
        this.fileOutputPath = fileOutputPath;
    }

    public void setTemplate(String templatePath) { this.templatePath = templatePath; }

    private TemplateManager() {
        this.fUtils = new FileUtils();
        this.cfg = new Configuration();
        this.cfg.setObjectWrapper(new DefaultObjectWrapper());
    }

    public static TemplateManager getInstance() {
        if (templateManager == null) {
            templateManager = new TemplateManager();
        }
        return templateManager;
    }


    public String process(Map<String, String> values) throws IOException, TemplateException {
        File templatefile = new File(this.templatePath);
        cfg.setDirectoryForTemplateLoading(new File(templatefile.getParent()));
        Template template = cfg.getTemplate(templatefile.getName());

        StringWriter writer = new StringWriter();
        //Call TestDataManager
        template.process(values, writer);
        String content = writer.toString();
        if (fileOutputPath == null) {
            return content;
        } else {
            fUtils.createFile(fileOutputPath, content);
            return content;
        }

    }
}
