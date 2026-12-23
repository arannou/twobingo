package com.twobingo.controller;

import com.corundumstudio.socketio.SocketIOServer;
import com.jayway.jsonpath.JsonPath;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.model.TokenHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TB-24: login limit, token lifetime and hashed tokens, through the REST API and the database. */
@SpringBootTest(classes = TwobingoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class LoginProtectionTest {

    private static final String API = "/api/twobingo";
    private static final String PASSWORD = "grid-secret-1";
    private static final String ADDRESS = "203.0.113.1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private final String username = "user-" + UUID.randomUUID().toString().substring(0, 8);

    private static String body(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private ResultActions registerFrom(String address, String name) throws Exception {
        return mockMvc.perform(post(API + "/users/register").contentType(MediaType.APPLICATION_JSON)
                .content(body(name, PASSWORD)).with(from(address)));
    }

    private String createOpenGrid() {
        String shareUrl = "s-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO grid (name, size, share_url, join_mode) VALUES ('g', 3, ?, 'OPEN')", shareUrl);
        return shareUrl;
    }

    private ResultActions join(String shareUrl, String pseudo, String address, String token) throws Exception {
        MockHttpServletRequestBuilder request = post(API + "/join/" + shareUrl)
                .contentType(MediaType.APPLICATION_JSON).content("{\"pseudo\":\"" + pseudo + "\"}").with(from(address));
        return mockMvc.perform(token == null ? request : request.header("Authorization", "Bearer " + token));
    }

    private String register() throws Exception {
        String answer = mockMvc.perform(post(API + "/users/register").contentType(MediaType.APPLICATION_JSON)
                .content(body(username, PASSWORD)).with(from(UUID.randomUUID().toString())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.connectionToken");
    }

    private ResultActions login(String password, String address) throws Exception {
        return mockMvc.perform(post(API + "/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(body(username, password))
                // chosen by the client: it must not change the address used by the limit
                .header("X-Forwarded-For", UUID.randomUUID().toString())
                .with(from(address)));
    }

    private ResultActions validate(String token) throws Exception {
        return mockMvc.perform(post(API + "/validate-token").header("Authorization", "Bearer " + token));
    }

    private void setLastUse(LocalDateTime date) {
        jdbc.update("UPDATE useraccount SET connection_token_used_at = ? WHERE username = ?", date, username);
    }

    @Test
    void login_afterFiveFailures_isBlockedForThisAddressOnly(CapturedOutput output) throws Exception {
        register();
        for (int i = 0; i < 5; i++) {
            login("wrong-password", ADDRESS).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("E003-invalid-credentials"));
        }

        login(PASSWORD, ADDRESS).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("E037-too-many-login-attempts"));
        login(PASSWORD, "203.0.113.2").andExpect(status().isOk());

        assertThat(output).contains("Failed login for username '" + username + "' from " + ADDRESS)
                .doesNotContain("wrong-password");
    }

    @Test
    void login_success_resetsTheCounter() throws Exception {
        register();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                login("wrong-password", ADDRESS).andExpect(status().isUnauthorized());
            }
            login(PASSWORD, ADDRESS).andExpect(status().isOk());
        }
    }

    @Test
    void login_withLineBreakInUsername_writesOneLogLine(CapturedOutput output) throws Exception {
        mockMvc.perform(post(API + "/users/login").contentType(MediaType.APPLICATION_JSON)
                .content(body("bad\\nFAKE LOG LINE", "wrong-password"))).andExpect(status().isUnauthorized());

        assertThat(output).contains("'bad_FAKE LOG LINE'").doesNotContain("\nFAKE LOG LINE");
    }

    @Test
    void connectionToken_expiresAfter30DaysWithoutUse_andEachUseExtendsIt() throws Exception {
        String token = register();

        setLastUse(LocalDateTime.now().minusDays(29));
        validate(token).andExpect(status().isOk());
        LocalDateTime lastUse = jdbc.queryForObject(
                "SELECT connection_token_used_at FROM useraccount WHERE username = ?", LocalDateTime.class, username);
        assertThat(lastUse).isAfter(LocalDateTime.now().minusMinutes(5));

        setLastUse(LocalDateTime.now().minusDays(30).minusMinutes(1));
        validate(token).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E001-invalid-token"));
    }

    @Test
    void database_hasOnlyTheHashOfTheTokens() throws Exception {
        String token = register();
        String hash = jdbc.queryForObject(
                "SELECT connection_token_hash FROM useraccount WHERE username = ?", String.class, username);
        assertThat(hash).isEqualTo(TokenHasher.hash(token));
        // a stolen hash is not a token
        validate(hash).andExpect(status().isUnauthorized());

        // a guest gets their raw token back on each join, and the database has its hash
        String shareUrl = "share-" + username;
        jdbc.update("INSERT INTO grid (name, size, share_url, join_mode) VALUES ('g', 3, ?, 'OPEN')", shareUrl);
        String joined = mockMvc.perform(post(API + "/join/" + shareUrl).contentType(MediaType.APPLICATION_JSON)
                .content("{\"pseudo\":\"Toto\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String guestToken = JsonPath.read(joined, "$.guestToken");
        mockMvc.perform(post(API + "/join/" + shareUrl).header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.guestToken").value(guestToken));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM participation WHERE guest_token_hash = ?",
                Integer.class, TokenHasher.hash(guestToken))).isEqualTo(1);

        // a guest token never expires, whatever its age
        jdbc.update("UPDATE participation SET created_at = ? WHERE guest_token_hash = ?",
                LocalDateTime.now().minusYears(2), TokenHasher.hash(guestToken));
        mockMvc.perform(get(API + "/grids/user").header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isOk());
    }

    @Test
    void register_afterTenAttempts_isBlockedForThisAddressOnly() throws Exception {
        String address = "198.51.100.1";
        for (int i = 0; i < 9; i++) {
            registerFrom(address, username + i).andExpect(status().isCreated());
        }
        registerFrom(address, username + 0).andExpect(status().isBadRequest());

        registerFrom(address, username + "x").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("E038-too-many-register-attempts"));
        registerFrom("198.51.100.2", username + "x").andExpect(status().isCreated());
    }

    @Test
    void join_afterThreeAttemptsOnTheSameGrid_isBlocked() throws Exception {
        String grid = createOpenGrid();
        String token = register();
        String joined = join(grid, "P1", ADDRESS, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String guestToken = JsonPath.read(joined, "$.guestToken");
        join(grid, "P1", ADDRESS, null).andExpect(status().isConflict());
        join(grid, "P3", ADDRESS, null).andExpect(status().isOk());

        join(grid, "P4", ADDRESS, null).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("E039-too-many-join-attempts"));
        // another grid, another address, a player with an account: not blocked
        join(createOpenGrid(), "P4", ADDRESS, null).andExpect(status().isOk());
        join(grid, "P4", "203.0.113.2", null).andExpect(status().isOk());
        join(grid, "P5", ADDRESS, token).andExpect(status().isOk());
        // a player who already joined can open the link as often as they want
        for (int i = 0; i < 5; i++) {
            join(grid, "P1", ADDRESS, guestToken).andExpect(status().isOk());
        }
    }
}
