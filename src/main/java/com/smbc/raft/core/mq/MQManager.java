package com.smbc.raft.core.mq;

/**
 * Handles sending and receiving messages via the configured message queue.
 */
public class MQManager {

    public void connect(String queueName) {
        // TODO: establish MQ connection
    }

    public void send(String queueName, String message) {
        // TODO: publish message to queue
    }

    public String receive(String queueName) {
        // TODO: consume message from queue
        return null;
    }
}
