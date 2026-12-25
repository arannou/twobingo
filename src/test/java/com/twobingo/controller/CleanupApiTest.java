package com.twobingo.controller;

import com.corundumstudio.socketio.BroadcastOperations;
import com.corundumstudio.socketio.SocketIOServer;
import com.jayway.jsonpath.JsonPath;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.model.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TB-16: access to the cleanup, its rules and its deletions, through the REST API and the database. */
@SpringBootTest(classes = TwobingoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CleanupApiTest {

    private static final String API = "/api/twobingo";
    private static final String CLEANUP = API + "/admin/cleanup";
    private static final LocalDateTime NOW = LocalDateTime.now();
    private static final LocalDateTime OLD_ACCOUNT = NOW.minusYears(2).minusDays(1);
    private static final LocalDateTime OLD_GRID = NOW.minusMonths(12).minusDays(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private final Map<Long, BroadcastOperations> rooms = new HashMap<>();

    @BeforeEach
    void setUp() {
        when(socketIOServer.getRoomOperations(anyString())).thenAnswer(call -> room(
                Long.parseLong(call.<String>getArgument(0).substring("grid:".length()))));
    }

    private BroadcastOperations room(long gridId) {
        return rooms.computeIfAbsent(gridId, id -> mock(BroadcastOperations.class));
    }

    // --- helpers ---

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private long account(LocalDateTime createdAt, LocalDateTime lastLoginAt, LocalDateTime tokenUsedAt) {
        String name = unique("user");
        jdbc.update("INSERT INTO useraccount (username, avatar_image_path, password, created_at, last_login_at,"
                + " connection_token_used_at) VALUES (?, 'sky.svg', 'x', ?, ?, ?)", name, createdAt, lastLoginAt,
                tokenUsedAt);
        return jdbc.queryForObject("SELECT id FROM useraccount WHERE username = ?", Long.class, name);
    }

    private long grid(Long creatorId, boolean archived, LocalDateTime lastActivityAt) {
        String shareUrl = unique("s");
        jdbc.update("INSERT INTO grid (name, size, share_url, join_mode, user_id, is_archived, last_activity_at)"
                + " VALUES ('g', 1, ?, 'OPEN', ?, ?, ?)", shareUrl, creatorId, archived, lastActivityAt);
        long id = jdbc.queryForObject("SELECT id FROM grid WHERE share_url = ?", Long.class, shareUrl);
        jdbc.update("INSERT INTO cell (grid_id, content, is_checked, position, created_at) VALUES (?, 'c', FALSE, 1, ?)", id,
                NOW);
        return id;
    }

    private void participation(long gridId, Long userId) {
        jdbc.update("INSERT INTO participation (grid_id, user_id, pseudo, pseudo_key, status) VALUES (?, ?, 'p', ?,"
                + " 'APPROVED')", gridId, userId, unique("p"));
    }

    private int count(String table, String column, long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, id);
    }

    private LocalDateTime lastActivity(long gridId) {
        return jdbc.queryForObject("SELECT last_activity_at FROM grid WHERE id = ?", LocalDateTime.class, gridId);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        String address = UUID.randomUUID().toString();
        return request.contentType(MediaType.APPLICATION_JSON).content(body).with(r -> {
            r.setRemoteAddr(address);
            return r;
        });
    }

    private String openSession(long userId) {
        String token = UUID.randomUUID().toString();
        jdbc.update("UPDATE useraccount SET connection_token_hash = ?, connection_token_used_at = ? WHERE id = ?",
                TokenHasher.hash(token), LocalDateTime.now(), userId);
        return "Bearer " + token;
    }

    /** Logs in like the login page: the password is sent in Base64. */
    private String adminToken() throws Exception {
        String password = Base64.getEncoder().encodeToString("admin".getBytes(StandardCharsets.ISO_8859_1));
        String answer = mockMvc.perform(json(post(API + "/users/login"),
                "{\"username\":\"admin\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(true))
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(answer, "$.connectionToken");
    }

    private void runCleanup() throws Exception {
        mockMvc.perform(post(CLEANUP).header("Authorization", adminToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failures").value(0));
    }

    // --- access ---

    @Test
    void onlyTheAdmin_canSeeAndRunTheCleanup() throws Exception {
        long oldGrid = grid(null, true, OLD_GRID);
        String user = openSession(account(NOW, null, null));
        String guest = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO participation (grid_id, pseudo, pseudo_key, status, guest_token_hash)"
                + " VALUES (?, 'g', ?, 'APPROVED', ?)", grid(null, false, NOW), unique("g"), TokenHasher.hash(guest));

        for (String token : List.of(user, "Bearer " + guest)) {
            mockMvc.perform(get(CLEANUP).header("Authorization", token)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("E041-admin-only"));
            mockMvc.perform(post(CLEANUP).header("Authorization", token)).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(CLEANUP)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(CLEANUP).header("Authorization", "Bearer unknown")).andExpect(status().isUnauthorized());
        assertThat(count("grid", "id", oldGrid)).isEqualTo(1);

        mockMvc.perform(post(API + "/validate-token").header("Authorization", user))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(false));
    }

    @Test
    void registration_cannotCreateAnAdmin() throws Exception {
        String name = unique("user");
        mockMvc.perform(json(post(API + "/users/register"), "{\"username\":\"" + name
                + "\",\"password\":\"grid-secret-1\",\"admin\":true,\"isAdmin\":true}")).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("SELECT is_admin FROM useraccount WHERE username = ?", Boolean.class, name))
                .isFalse();
    }

    // --- candidates ---

    @Test
    void status_listsWhatTheCleanupWouldDelete() throws Exception {
        long oldAccount = account(NOW.minusYears(4), OLD_ACCOUNT.minusDays(9), OLD_ACCOUNT);
        long oldGrid = grid(oldAccount, true, OLD_GRID);
        grid(oldAccount, false, NOW);
        long recentGrid = grid(oldAccount, true, NOW.minusMonths(11));

        mockMvc.perform(get(CLEANUP).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.automatic").value(false))
                .andExpect(jsonPath("$.archivedGridMonths").value(12))
                .andExpect(jsonPath("$.inactiveAccountYears").value(2))
                .andExpect(jsonPath("$.grids[*].id", hasItem((int) oldGrid)))
                .andExpect(jsonPath("$.grids[*].id", not(hasItem((int) recentGrid))))
                .andExpect(jsonPath("$.accounts[?(@.id == " + oldAccount + ")].gridCount", hasItem(3)))
                .andExpect(jsonPath("$.accounts[?(@.id == " + oldAccount + ")].lastActivityAt",
                        hasItem(startsWith(OLD_ACCOUNT.toLocalDate().toString()))))
                .andExpect(jsonPath("$..password").isEmpty());
    }

    // --- deletions ---

    @Test
    void cleanup_deletesOnlyTheOldArchivedGrids() throws Exception {
        long old = grid(null, true, OLD_GRID);
        participation(old, null);
        long recent = grid(null, true, NOW.minusMonths(11));
        long notArchived = grid(null, false, NOW.minusYears(5));
        long unknownActivity = grid(null, true, null);

        runCleanup();

        assertThat(count("grid", "id", old)).isZero();
        assertThat(count("cell", "grid_id", old)).isZero();
        assertThat(count("participation", "grid_id", old)).isZero();
        verify(room(old)).sendEvent(eq("grid:deleted"), any(Object.class));
        for (long kept : List.of(recent, notArchived, unknownActivity)) {
            assertThat(count("grid", "id", kept)).isEqualTo(1);
            verify(room(kept), never()).sendEvent(anyString(), any(Object.class));
        }
    }

    @Test
    void cleanup_keepsAnAccountWithOneRecentActivity() throws Exception {
        long recentLogin = account(OLD_ACCOUNT, NOW.minusYears(1), null);
        long recentSession = account(OLD_ACCOUNT, OLD_ACCOUNT, NOW.minusYears(1));
        long recentAccount = account(NOW.minusYears(1), null, null);
        long neverLoggedIn = account(OLD_ACCOUNT, null, null);

        runCleanup();

        for (long kept : List.of(recentLogin, recentSession, recentAccount)) {
            assertThat(count("useraccount", "id", kept)).isEqualTo(1);
        }
        assertThat(count("useraccount", "id", neverLoggedIn)).isZero();
    }

    @Test
    void cleanup_neverDeletesTheAdmin() throws Exception {
        String token = adminToken();
        jdbc.update("UPDATE useraccount SET created_at = ?, last_login_at = ? WHERE username = 'admin'", OLD_ACCOUNT,
                OLD_ACCOUNT);
        long oldAdmin = account(OLD_ACCOUNT, null, null);
        jdbc.update("UPDATE useraccount SET is_admin = TRUE WHERE id = ?", oldAdmin);

        mockMvc.perform(post(CLEANUP).header("Authorization", token)).andExpect(status().isOk());

        assertThat(count("useraccount", "id", oldAdmin)).isEqualTo(1);
        jdbc.update("DELETE FROM useraccount WHERE id = ?", oldAdmin);
    }

    @Test
    void cleanup_deletesTheAccountWithItsGridsAndParticipations() throws Exception {
        long old = account(OLD_ACCOUNT, null, null);
        long player = account(NOW, null, null);
        long ownGrid = grid(old, false, NOW);
        participation(ownGrid, old);
        participation(ownGrid, player);
        long otherGrid = grid(player, false, NOW);
        participation(otherGrid, player);
        participation(otherGrid, old);

        runCleanup();

        assertThat(count("useraccount", "id", old)).isZero();
        assertThat(count("grid", "id", ownGrid)).isZero();
        assertThat(count("participation", "user_id", old)).isZero();
        verify(room(ownGrid)).sendEvent(eq("grid:deleted"), any(Object.class));

        assertThat(count("useraccount", "id", player)).isEqualTo(1);
        assertThat(count("grid", "id", otherGrid)).isEqualTo(1);
        assertThat(count("participation", "grid_id", otherGrid)).isEqualTo(1);
        verify(room(otherGrid)).sendEvent(eq("grid:updated"), any(Object.class));
        verify(room(otherGrid), never()).sendEvent(eq("grid:deleted"), any(Object.class));
    }

    // --- last activity ---

    @Test
    void checkAndJoin_areAnActivityOfTheGrid() throws Exception {
        long creator = account(NOW, null, null);
        String token = openSession(creator);
        long gridId = grid(creator, false, OLD_GRID);
        participation(gridId, creator);
        long cellId = jdbc.queryForObject("SELECT id FROM cell WHERE grid_id = ?", Long.class, gridId);
        String shareUrl = jdbc.queryForObject("SELECT share_url FROM grid WHERE id = ?", String.class, gridId);

        List<MockHttpServletRequestBuilder> requests = List.of(
                json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", token),
                json(post(API + "/join/" + shareUrl), "{\"pseudo\":\"Zoe\"}"));
        for (MockHttpServletRequestBuilder request : requests) {
            jdbc.update("UPDATE grid SET last_activity_at = ? WHERE id = ?", OLD_GRID, gridId);
            mockMvc.perform(request).andExpect(status().is2xxSuccessful());
            assertThat(lastActivity(gridId)).isAfter(NOW.minusMinutes(5));
        }
    }

    /** Decision 2026-12-25: archiving does not start the 12 months again. */
    @Test
    void archive_isNotAnActivity_soAnOldGridIsDeletedByTheNextCleanup() throws Exception {
        long creator = account(NOW, null, null);
        String token = openSession(creator);
        long gridId = grid(creator, false, OLD_GRID);
        LocalDateTime before = lastActivity(gridId);

        for (boolean archived : new boolean[] { true, false, true }) {
            mockMvc.perform(json(put(API + "/grids/" + gridId + "/archive"), "{\"archived\":" + archived + "}")
                    .header("Authorization", token)).andExpect(status().isOk());
            assertThat(lastActivity(gridId)).isEqualTo(before);
        }
        runCleanup();

        assertThat(count("grid", "id", gridId)).isZero();
    }

    /** A user with a long session does not log in for years: the logout must not make the account look old. */
    @Test
    void logout_keepsTheLastActivityOfTheAccount() throws Exception {
        long user = account(OLD_ACCOUNT, OLD_ACCOUNT, null);
        mockMvc.perform(post(API + "/users/logout").header("Authorization", openSession(user)))
                .andExpect(status().isOk());

        runCleanup();

        assertThat(count("useraccount", "id", user)).isEqualTo(1);
    }
}
