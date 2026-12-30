package com.smbc.raft.core.email;

import java.io.File;

@FunctionalInterface
public interface MailSender {
    void send(String subject, String htmlBody, File attachment) throws Exception;
}
