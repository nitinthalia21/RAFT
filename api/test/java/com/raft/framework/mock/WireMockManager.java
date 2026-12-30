package com.raft.framework.mock;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.raft.framework.config.RaftProperties;
import lombok.extern.slf4j.Slf4j;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

/**
 * Manages the lifecycle of an embedded WireMock server and points
 * {@code raft.base-url} at it while mock mode is enabled.
 */
@Slf4j
public class WireMockManager {

    private WireMockServer server;

    public synchronized void start(RaftProperties raftProperties) {
        if (isRunning()) {
            return;
        }
        RaftProperties.Mock mock = raftProperties.getMock();
        var config = wireMockConfig().usingFilesUnderClasspath(mock.getStubsPath());
        config = mock.getPort() > 0 ? config.port(mock.getPort()) : config.dynamicPort();
        server = new WireMockServer(config);
        server.start();
        raftProperties.setBaseUrl(server.baseUrl());
        log.info("[RAFT] WireMock started on port {} (stubs: {})", server.port(), mock.getStubsPath());
    }

    public synchronized void stop() {
        if (isRunning()) {
            server.stop();
            log.info("[RAFT] WireMock stopped");
        }
    }

    public boolean isRunning() {
        return server != null && server.isRunning();
    }

    public int port() {
        if (!isRunning()) {
            throw new IllegalStateException("WireMock server is not running");
        }
        return server.port();
    }

    public WireMockServer getServer() {
        return server;
    }
}
