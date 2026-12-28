package com.twobingo.config;

import com.corundumstudio.socketio.AuthorizationListener;
import com.corundumstudio.socketio.HandshakeData;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaders;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** TB-19: the list of allowed frontend origins, and the socket handshake check that uses it. */
class AllowedOriginsTest {

    private final AllowedOrigins allowedOrigins =
            new AllowedOrigins("http://localhost:5173, https://twobingo.example.com/");

    @Test
    void parseTrimsValuesAndRemovesTrailingSlash() {
        assertThat(allowedOrigins.getOrigins())
                .containsExactly("http://localhost:5173", "https://twobingo.example.com");
    }

    @Test
    void parseRefusesWildcard() {
        assertThatThrownBy(() -> new AllowedOrigins("http://localhost:5173,*"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("wildcard");
        assertThatThrownBy(() -> new AllowedOrigins("https://*.example.com"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void parseRefusesEmptyList() {
        assertThatThrownBy(() -> new AllowedOrigins("")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AllowedOrigins(" , ")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AllowedOrigins(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void isAllowedOnlyForListedOrigins() {
        assertThat(allowedOrigins.isAllowed("http://localhost:5173")).isTrue();
        assertThat(allowedOrigins.isAllowed("https://twobingo.example.com")).isTrue();
        assertThat(allowedOrigins.isAllowed("https://evil.example.com")).isFalse();
        assertThat(allowedOrigins.isAllowed("http://localhost:5174")).isFalse();
        // no Origin header: not a cross-origin browser request
        assertThat(allowedOrigins.isAllowed(null)).isTrue();
        assertThat(allowedOrigins.isAllowed("")).isTrue();
    }

    @Test
    void socketHandshakeIsRefusedForUnknownOrigin() {
        AuthorizationListener listener = SocketIOConfig.originCheck(allowedOrigins);

        assertThat(listener.getAuthorizationResult(handshake("http://localhost:5173")).isAuthorized()).isTrue();
        assertThat(listener.getAuthorizationResult(handshake("https://evil.example.com")).isAuthorized()).isFalse();
        assertThat(listener.getAuthorizationResult(handshake(null)).isAuthorized()).isTrue();
    }

    private static HandshakeData handshake(String origin) {
        HttpHeaders headers = new DefaultHttpHeaders();
        if (origin != null) {
            headers.add("Origin", origin);
        }
        return new HandshakeData(headers, Map.of(), new InetSocketAddress("127.0.0.1", 50000),
                "/socket.io/", false);
    }
}
