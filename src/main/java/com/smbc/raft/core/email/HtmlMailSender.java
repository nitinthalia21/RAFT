package com.smbc.raft.core.email;

import java.io.File;

@FunctionalInterface
public interface HtmlMailSender {
    void send(String subject, HtmlEmailContent content, File attachment) throws Exception;
}
