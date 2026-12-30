package com.smbc.raft.core.reporting.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.core.reporting.RaftReport;
import com.smbc.raft.core.reporting.config.ReportConfig;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.http.Header;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * REST Assured filter that logs every request and response (each retry attempt included) to the
 * running Cucumber step, so API scenarios get step-level reporting. Headers listed in
 * the api.maskHeaders option are masked; bodies are pretty-printed and truncated to
 * api.maxBodyChars. A reporting problem is logged and never fails the request.
 */
public class RaftApiReportFilter implements Filter {

    private static final Logger LOG = LoggerFactory.getLogger(RaftApiReportFilter.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ReportConfig config;

    public RaftApiReportFilter() {
        this(ReportConfig.get());
    }

    public RaftApiReportFilter(ReportConfig config) {
        this.config = config;
    }

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification responseSpec,
                           FilterContext context) {
        if (!config.isApiLogEnabled()) {
            return context.next(request, responseSpec);
        }
        Response response;
        try {
            response = context.next(request, responseSpec);
        } catch (RuntimeException e) {
            report(describeRequest(request).append("Request failed: ").append(e.getMessage()).toString());
            throw e;
        }
        report(describeRequest(request).append(describeResponse(response)).toString());
        return response;
    }

    private StringBuilder describeRequest(FilterableRequestSpecification request) {
        StringBuilder text = new StringBuilder()
                .append(request.getMethod()).append(' ').append(request.getURI()).append('\n');
        for (Header header : request.getHeaders()) {
            String value = config.isApiHeaderMasked(header.getName()) ? "*****" : header.getValue();
            text.append(header.getName()).append(": ").append(value).append('\n');
        }
        Object body = request.getBody();
        if (body != null) {
            text.append("Request body:\n").append(formatBody(String.valueOf(body))).append('\n');
        }
        return text;
    }

    private String describeResponse(Response response) {
        StringBuilder text = new StringBuilder()
                .append("Response: ").append(response.getStatusLine())
                .append(" (").append(response.getTime()).append(" ms)\n");
        String body = response.asString();
        if (body != null && !body.isEmpty()) {
            text.append("Response body:\n").append(formatBody(body));
        }
        return text.toString();
    }

    private String formatBody(String body) {
        String pretty;
        try {
            pretty = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(MAPPER.readTree(body));
        } catch (JsonProcessingException e) {
            pretty = body;
        }
        int max = config.getApiMaxBodyChars();
        return pretty.length() <= max ? pretty
                : pretty.substring(0, max) + "\n... (" + (pretty.length() - max) + " more characters)";
    }

    private static void report(String text) {
        try {
            RaftReport.log(text);
        } catch (RuntimeException e) {
            LOG.warn("Could not add the API call to the report", e);
        }
    }
}
