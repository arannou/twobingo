package com.twobingo.config;

import com.corundumstudio.socketio.SocketIOServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class SocketIOConfigTest {

    private final SocketIOConfig socketIOConfig = new SocketIOConfig();

    @AfterEach
    void stopServer() {
        socketIOConfig.stopSocketIOServer();
    }

    /**
     * TB-25: with a session id taken from the "io" cookie, two tabs of a browser share one socket session, and the grid
     * events are lost.
     */
    @Test
    void eachSocketHasItsOwnSessionId() {
        ReflectionTestUtils.setField(socketIOConfig, "port", 0);
        ReflectionTestUtils.setField(socketIOConfig, "host", "127.0.0.1");

        SocketIOServer server = socketIOConfig.socketIOServer(new AllowedOrigins("http://localhost"));

        assertThat(server.getConfiguration().isRandomSession()).isTrue();
    }
}
