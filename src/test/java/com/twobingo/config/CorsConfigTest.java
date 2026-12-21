package com.twobingo.config;

import com.corundumstudio.socketio.SocketIOServer;
import com.twobingo.app.TwobingoApplication;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TB-19: the REST API answers CORS requests only for the configured frontend origins. */
@SpringBootTest(classes = TwobingoApplication.class,
        properties = "twobingo.cors.allowed-origins=https://twobingo.example.com")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsConfigTest {

    private static final String HEALTH = "/api/twobingo/health";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    @Test
    void preflightFromAllowedOriginIsAccepted() throws Exception {
        mockMvc.perform(options(HEALTH)
                        .header(HttpHeaders.ORIGIN, "https://twobingo.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://twobingo.example.com"));
    }

    @Test
    void preflightFromOtherOriginIsRefused() throws Exception {
        mockMvc.perform(options(HEALTH)
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void requestFromOtherOriginIsRefused() throws Exception {
        mockMvc.perform(get(HEALTH).header(HttpHeaders.ORIGIN, "https://evil.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void requestFromAllowedOriginGetsCorsHeader() throws Exception {
        mockMvc.perform(get(HEALTH).header(HttpHeaders.ORIGIN, "https://twobingo.example.com"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://twobingo.example.com"));
    }

    @Test
    void requestWithoutOriginIsNotAffected() throws Exception {
        mockMvc.perform(get(HEALTH)).andExpect(status().isOk());
    }
}
