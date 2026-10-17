package com.smbc.raft.core.xml;

import java.util.Map;

public class XMLTransformerBuilder {
    Map<String, String> fieldXPathMapping = null;
    String rootName = null;
    Boolean ignoreDeclaration = false;
    int indentNumber = 5;

    public XMLTransformerBuilder withIndentNumber(int indentNumber) {
        this.indentNumber = indentNumber;
        return this;
    }

    public XMLTransformerBuilder withIgnoreDeclaration(Boolean ignoreDeclaration) {
        this.ignoreDeclaration = ignoreDeclaration;
        return this;
    }

    public XMLTransformerBuilder withRoot(String rootName) {
        this.rootName = rootName;
        return this;
    }

    public XMLTransformerBuilder withXPathMapping(Map<String, String> fieldXPathMapping) {
        this.fieldXPathMapping = fieldXPathMapping;
        return this;
    }

    public XMLTransformer build() {
        return new XMLTransformer(this);
    }

}