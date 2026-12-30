package com.twobingo.controller;

import com.corundumstudio.socketio.BroadcastOperations;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.jayway.jsonpath.JsonPath;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.model.TokenHasher;
import com.twobingo.service.Requester;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests of the REST API (controller + services + repositories) on an in-memory H2 database.
 * The Socket.io server is mocked so that no network port is opened; room emissions are verified on it.
 */
@SpringBootTest(classes = TwobingoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TwobingoControllerTest {

    private static final String API = "/api/twobingo";

    @Autowired
    private MockMvc mockMvc;

    // RETURNS_MOCKS: the socket handler registers its listeners on a mocked namespace at startup
    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private BroadcastOperations roomOperations;

    @BeforeEach
    void setUp() {
        roomOperations = mock(BroadcastOperations.class);
        when(socketIOServer.getRoomOperations(anyString())).thenReturn(roomOperations);
    }

    // --- helpers ---

    private static String uniqueName(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        // each request has its own address: these tests are not about the limits of attempts (see LoginProtectionTest)
        String address = UUID.randomUUID().toString();
        return builder.contentType(MediaType.APPLICATION_JSON).content(body).with(request -> {
            request.setRemoteAddr(address);
            return request;
        });
    }

    private static final String PASSWORD = "grid-secret-1";

    private static String credentials(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private String register(String username) throws Exception {
        MvcResult result = mockMvc.perform(json(post(API + "/users/register"), credentials(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn();
        return "Bearer " + JsonPath.read(result.getResponse().getContentAsString(), "$.connectionToken");
    }

    private String newUser() throws Exception {
        return register(uniqueName("user"));
    }

    private static String gridBody(String name) {
        // a full 3x3 grid: a grid with empty cells cannot be played (decision 2026-12-19 #2)
        StringBuilder cells = new StringBuilder();
        for (int position = 1; position <= 9; position++) {
            cells.append(position > 1 ? "," : "")
                    .append("{\"content\":\"c").append(position).append("\",\"checked\":false,\"position\":")
                    .append(position).append("}");
        }
        return "{\"name\":\"" + name + "\",\"size\":3,\"theme\":\"t\",\"color\":\"blue\",\"cells\":[" + cells + "]}";
    }

    /** Creates a grid and returns its JSON response. */
    private String createGrid(String token) throws Exception {
        return mockMvc.perform(json(post(API + "/grids"), gridBody("My grid")).header("Authorization", token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private static long id(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }

    private MockHttpServletRequestBuilder joinModeRequest(long gridId, String mode, String token) {
        return json(put(API + "/grids/" + gridId + "/join-mode"), "{\"joinMode\":\"" + mode + "\"}")
                .header("Authorization", token);
    }

    private MockHttpServletRequestBuilder archiveRequest(long gridId, String token) {
        return json(put(API + "/grids/" + gridId + "/archive"), "{\"archived\":true}").header("Authorization", token);
    }

    private String join(String token, String shareURL) throws Exception {
        // the pseudo must be unique in a grid
        return mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"" + uniqueName("Player") + "\"}")
                .header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // --- health & users ---

    @Test
    void health_isPublic() throws Exception {
        mockMvc.perform(get(API + "/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void register_returnsUserWithoutPassword() throws Exception {
        String username = uniqueName("reg");
        mockMvc.perform(json(post(API + "/users/register"), credentials(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.connectionToken").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void register_withMissingFields_isBadRequest() throws Exception {
        mockMvc.perform(json(post(API + "/users/register"), "{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E007-username-required"))
                .andExpect(jsonPath("$.message").value("Username is required"));
        mockMvc.perform(json(post(API + "/users/register"), "{\"username\":\"someone\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E008-password-required"));
    }

    @Test
    void register_withExistingUsername_isBadRequest() throws Exception {
        String username = uniqueName("dup");
        register(username);

        mockMvc.perform(json(post(API + "/users/register"), credentials(username, "other-secret-2")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E009-username-used"));
    }

    @Test
    void login_validateToken_logout_flow() throws Exception {
        String username = uniqueName("login");
        register(username);

        MvcResult login = mockMvc.perform(json(post(API + "/users/login"), credentials(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connectionToken").isNotEmpty())
                .andReturn();
        String token = "Bearer " + JsonPath.read(login.getResponse().getContentAsString(), "$.connectionToken");

        mockMvc.perform(post(API + "/validate-token").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username));

        mockMvc.perform(post(API + "/users/logout").header("Authorization", token))
                .andExpect(status().isOk());

        // the token is no longer accepted by the security layer
        mockMvc.perform(post(API + "/validate-token").header("Authorization", token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void register_withWeakPassword_isBadRequest() throws Exception {
        mockMvc.perform(json(post(API + "/users/register"), credentials(uniqueName("user"), "Password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E035-password-too-weak"));
    }

    @Test
    void login_withoutPassword_isUnauthorized() throws Exception {
        String username = uniqueName("user");
        register(username);

        mockMvc.perform(json(post(API + "/users/login"), "{\"username\":\"" + username + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E003-invalid-credentials"));
    }

    @Test
    void login_withWrongPassword_isUnauthorized() throws Exception {
        String username = uniqueName("badpwd");
        register(username);

        mockMvc.perform(json(post(API + "/users/login"), credentials(username, "nope")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E003-invalid-credentials"))
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void protectedEndpoint_withoutValidToken_isUnauthorized() throws Exception {
        // TBBUG-004: 401, not 403
        mockMvc.perform(json(post(API + "/grids"), gridBody("x")).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E001-invalid-token"));
        mockMvc.perform(get(API + "/grids/user"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E001-invalid-token"));
    }

    // --- grids ---

    @Test
    void createGrid_returnsGridAndCreatorParticipates() throws Exception {
        String token = newUser();

        long gridId = id(createGrid(token), "$.id");

        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("My grid"))
                .andExpect(jsonPath("$.joinMode").value("OPEN"))
                .andExpect(jsonPath("$.shareURL").isNotEmpty())
                .andExpect(jsonPath("$.cells", hasSize(9)));

        mockMvc.perform(get(API + "/grids/user").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids[*].id", hasItem((int) gridId)));
    }

    @Test
    void createGrid_withInvalidData_isBadRequest() throws Exception {
        String token = newUser();

        mockMvc.perform(json(post(API + "/grids"), gridBody("")).header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E021-grid-name-required"));
        mockMvc.perform(json(post(API + "/grids"), "{\"name\":\"n\",\"size\":3,\"cells\":[]}")
                .header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidJsonBody_isBadRequestWithCode() throws Exception {
        mockMvc.perform(json(post(API + "/grids"), "{not json").header("Authorization", newUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E028-invalid-request"));
    }

    @Test
    void getGrid_unknownId_isNotFound() throws Exception {
        mockMvc.perform(get(API + "/grids/999999").header("Authorization", newUser()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E010-grid-not-found"));
    }

    @Test
    void updateGrid_byCreator_updatesAndNotifiesRoom() throws Exception {
        String token = newUser();
        String grid = createGrid(token);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");
        clearInvocations(roomOperations);

        String body = "{\"name\":\"Renamed\",\"size\":3,\"cells\":[{\"id\":" + cellId
                + ",\"content\":\"changed\",\"isChecked\":false,\"position\":0}]}";
        mockMvc.perform(json(put(API + "/grids/" + gridId), body).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed"));

        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", gridId));
    }

    @Test
    void updateGrid_byApprovedParticipant_isForbiddenAndGridUnchanged() throws Exception {
        // decision 2026-12-22 #2: an approved player can play the grid, but not edit it
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String player = newUser();
        join(player, JsonPath.read(grid, "$.shareURL"));

        mockMvc.perform(json(put(API + "/grids/" + gridId), gridBody("Hijack")).header("Authorization", player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E014-creator-only"));

        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("My grid"));
    }

    @Test
    void updateGrid_byNonParticipant_isForbidden() throws Exception {
        long gridId = id(createGrid(newUser()), "$.id");

        mockMvc.perform(json(put(API + "/grids/" + gridId), gridBody("Hijack")).header("Authorization", newUser()))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateGrid_withCellOfAnotherGrid_isNotFoundAndCellUnchanged() throws Exception {
        // TBBUG-014: the cell id of the body was not checked, any user could take the cells of any grid
        String owner = newUser();
        String victim = createGrid(owner);
        long victimId = id(victim, "$.id");
        long victimCellId = id(victim, "$.cells[0].id");
        String attacker = newUser();
        long attackerGridId = id(createGrid(attacker), "$.id");

        String body = "{\"name\":\"Stolen\",\"size\":3,\"cells\":[{\"id\":" + victimCellId
                + ",\"content\":\"hacked\",\"isChecked\":true,\"position\":1}]}";
        mockMvc.perform(json(put(API + "/grids/" + attackerGridId), body).header("Authorization", attacker))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E011-cell-not-found"));

        String after = mockMvc.perform(get(API + "/grids/" + victimId).header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cells", hasSize(9)))
                .andReturn().getResponse().getContentAsString();
        assertThat(after).contains("\"c1\"").doesNotContain("hacked");
        mockMvc.perform(get(API + "/grids/" + attackerGridId).header("Authorization", attacker))
                .andExpect(jsonPath("$.name").value("My grid"));
    }

    @Test
    void createGrid_withNullIsChecked_canBeRead() throws Exception {
        // TB-19: a null "checked" was saved, then every read of the grid was an error 500
        String token = newUser();
        String body = "{\"name\":\"n\",\"size\":2,\"cells\":[null,{\"content\":\"a\",\"checked\":null,\"position\":1}]}";
        String grid = mockMvc.perform(json(post(API + "/grids"), body).header("Authorization", token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get(API + "/grids/" + id(grid, "$.id")).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cells", hasSize(1)))
                .andExpect(jsonPath("$.cells[0].isChecked").value(false));
    }

    @Test
    void createGrid_withTooLongName_isBadRequest() throws Exception {
        mockMvc.perform(json(post(API + "/grids"), gridBody("n".repeat(256))).header("Authorization", newUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E034-text-too-long"));
    }

    // --- cells ---

    @Test
    void checkCell_updatesCellAndEmitsCellChangedToRoom() throws Exception {
        String token = newUser();
        String grid = createGrid(token);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");

        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isChecked").value(true));

        verify(roomOperations).sendEvent("cell:changed",
                Map.of("gridId", gridId, "cellId", cellId, "isChecked", true));
    }

    @Test
    void checkCell_lastCell_emitsGridCompletedOnce() throws Exception {
        String token = newUser();
        // a full 2x2 grid: 4 cells
        String grid = mockMvc.perform(json(post(API + "/grids"), "{\"name\":\"Full\",\"size\":2,\"theme\":\"t\","
                        + "\"color\":\"blue\",\"cells\":[{\"content\":\"a\",\"position\":1},{\"content\":\"b\",\"position\":2},"
                        + "{\"content\":\"c\",\"position\":3},{\"content\":\"d\",\"position\":4}]}")
                        .header("Authorization", token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long gridId = id(grid, "$.id");
        Map<String, Object> completed = Map.of("gridId", gridId);

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(json(put(API + "/cells/" + id(grid, "$.cells[" + i + "].id")), "{\"checked\":true}")
                    .header("Authorization", token)).andExpect(status().isOk());
        }
        verify(roomOperations, never()).sendEvent("grid:completed", completed);

        long lastCell = id(grid, "$.cells[3].id");
        mockMvc.perform(json(put(API + "/cells/" + lastCell), "{\"checked\":true}").header("Authorization", token))
                .andExpect(status().isOk());
        // checking the same cell again does not send the event a second time
        mockMvc.perform(json(put(API + "/cells/" + lastCell), "{\"checked\":true}").header("Authorization", token))
                .andExpect(status().isOk());
        verify(roomOperations, times(1)).sendEvent("grid:completed", completed);
    }

    @Test
    void checkCell_gridWithEmptyCells_isConflict() throws Exception {
        String token = newUser();
        // a 3x3 grid with only 2 cells
        String grid = mockMvc.perform(json(post(API + "/grids"), "{\"name\":\"Draft\",\"size\":3,\"theme\":\"t\","
                        + "\"color\":\"blue\",\"cells\":[{\"content\":\"a\",\"position\":1},{\"content\":\"b\",\"position\":2}]}")
                        .header("Authorization", token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(json(put(API + "/cells/" + id(grid, "$.cells[0].id")), "{\"checked\":true}")
                        .header("Authorization", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E033-grid-not-full"));
    }

    @Test
    void checkCell_onArchivedGrid_isConflict() throws Exception {
        String token = newUser();
        String grid = createGrid(token);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");

        mockMvc.perform(archiveRequest(gridId, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isArchived").value(true));

        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E019-grid-read-only"));
    }

    // --- archive & join mode ---

    @Test
    void archive_movesGridToArchivedListAndIsCreatorOnly() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");

        mockMvc.perform(archiveRequest(gridId, newUser()))
                .andExpect(status().isForbidden());

        clearInvocations(roomOperations);
        mockMvc.perform(archiveRequest(gridId, creator))
                .andExpect(status().isOk());
        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", gridId));

        mockMvc.perform(get(API + "/grids/user").header("Authorization", creator))
                .andExpect(jsonPath("$.grids[*].id", not(hasItem((int) gridId))));
        mockMvc.perform(get(API + "/grids/user").param("archived", "true").header("Authorization", creator))
                .andExpect(jsonPath("$.grids[*].id", hasItem((int) gridId)));
    }

    @Test
    void archive_unknownGrid_isNotFound() throws Exception {
        mockMvc.perform(archiveRequest(999999L, newUser()))
                .andExpect(status().isNotFound());
    }

    @Test
    void setJoinMode_validatesValueAndIsCreatorOnly() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");

        mockMvc.perform(joinModeRequest(gridId, "WHATEVER", creator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E026-join-mode-invalid"));
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", newUser()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E014-creator-only"));

        clearInvocations(roomOperations);
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinMode").value("APPROVAL"));
        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", gridId));
    }

    // --- participations ---

    @Test
    void join_openGrid_approvesPlayerImmediately() throws Exception {
        String grid = createGrid(newUser());
        String shareURL = JsonPath.read(grid, "$.shareURL");

        String participation = join(newUser(), shareURL);

        assertThat((String) JsonPath.read(participation, "$.status")).isEqualTo("APPROVED");
        assertThat(id(participation, "$.gridId")).isEqualTo(id(grid, "$.id"));
    }

    @Test
    void join_unknownShareURL_isNotFound() throws Exception {
        mockMvc.perform(json(post(API + "/join/does-not-exist"), "{}").header("Authorization", newUser()))
                .andExpect(status().isNotFound());
    }

    @Test
    void approvalFlow_pendingPlayerIsApprovedOrRejectedByCreator() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());

        String player = newUser();
        long pendingId = id(join(player, shareURL), "$.id");
        long otherPendingId = id(join(newUser(), shareURL), "$.id");

        // a pending player cannot see the participants list; the creator sees pending requests
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending", hasSize(2)))
                .andExpect(jsonPath("$.approved", hasSize(1)));

        String approveUrl = API + "/grids/" + gridId + "/participations/" + pendingId + "/approve";
        // only the creator moderates
        mockMvc.perform(put(approveUrl).header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(approveUrl).header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        // approving an already approved participation is a conflict
        mockMvc.perform(put(approveUrl).header("Authorization", creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E020-participation-not-pending"));

        String rejectUrl = API + "/grids/" + gridId + "/participations/" + otherPendingId;
        mockMvc.perform(delete(rejectUrl).header("Authorization", creator))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(rejectUrl).header("Authorization", creator))
                .andExpect(status().isNotFound());

        // the approved player now sees the approved participants, never the pending ones
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved", hasSize(2)))
                .andExpect(jsonPath("$.pending", hasSize(0)));
    }

    @Test
    void pendingPlayer_cannotOpenTheGridUntilApproved() throws Exception {
        // TBBUG-008
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());

        String player = newUser();
        long pendingId = id(join(player, shareURL), "$.id");

        // the dashboard lists the grid with the pending status, without its cells
        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids", hasSize(1)))
                .andExpect(jsonPath("$.grids[0].participationStatus").value("PENDING"))
                .andExpect(jsonPath("$.grids[0].cells", hasSize(0)));
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E016-grid-not-visible"));
        // the creator still sees everything
        mockMvc.perform(get(API + "/grids/user").header("Authorization", creator))
                .andExpect(jsonPath("$.grids[0].participationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.grids[0].cells", hasSize(9)));

        mockMvc.perform(put(API + "/grids/" + gridId + "/participations/" + pendingId + "/approve")
                .header("Authorization", creator)).andExpect(status().isOk());

        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(jsonPath("$.grids[0].participationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.grids[0].cells", hasSize(9)));
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isOk());
    }

    // --- bugs TBBUG-001 to TBBUG-006 ---

    @Test
    void updateGrid_withoutCells_isBadRequest() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");

        // TBBUG-001: it was a NullPointerException answered as 404
        mockMvc.perform(json(put(API + "/grids/" + gridId), "{\"name\":\"n\",\"size\":3}")
                .header("Authorization", creator))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createGrid_withOnlyNullContents_isBadRequest() throws Exception {
        // TBBUG-002: null contents were counted as the text "null"
        String body = "{\"name\":\"n\",\"size\":3,\"cells\":[{\"position\":0},{\"position\":1}]}";
        mockMvc.perform(json(post(API + "/grids"), body).header("Authorization", newUser()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkCell_byNonParticipantOrUnknownCell_isRefused() throws Exception {
        String grid = createGrid(newUser());
        long cellId = id(grid, "$.cells[0].id");

        // TBBUG-003: only approved participants check cells, an unknown cell is 404 (it was 500)
        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", newUser()))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put(API + "/cells/999999"), "{\"checked\":true}").header("Authorization", newUser()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteGrid_isCreatorOnlyAndNotifiesTheRoom() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String player = newUser();
        join(player, JsonPath.read(grid, "$.shareURL"));

        // TBBUG-005: a participant who is not the creator cannot delete the grid
        mockMvc.perform(delete(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isNoContent());
        verify(roomOperations).sendEvent(eq("grid:deleted"), any(Object.class));
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isNotFound());
    }

    @Test
    void join_archivedGrid_isForbidden() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        mockMvc.perform(archiveRequest(id(grid, "$.id"), creator)).andExpect(status().isOk());

        // TBBUG-006: an archived grid cannot be joined
        mockMvc.perform(json(post(API + "/join/" + JsonPath.read(grid, "$.shareURL")), "{\"pseudo\":\"Late\"}")
                .header("Authorization", newUser()))
                .andExpect(status().isForbidden());
    }

    // --- TB-10: anonymous players ---

    private String joinAsGuest(String shareURL, String pseudo, String guestToken) throws Exception {
        MockHttpServletRequestBuilder request = json(post(API + "/join/" + shareURL), "{\"pseudo\":\"" + pseudo + "\"}");
        if (guestToken != null) {
            request = request.header("Authorization", "Bearer " + guestToken);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // --- bugs TBBUG-007, TBBUG-009 and TBBUG-010 ---

    @Test
    void getGrid_isOnlyForCreatorAndParticipants() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String player = newUser();
        join(player, JsonPath.read(grid, "$.shareURL"));

        // TBBUG-007: a registered user who did not join the grid cannot read it (nor its share URL)
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", newUser()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shareURL").isNotEmpty());
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) gridId));
    }

    @Test
    void gridUsersEndpoint_isRemoved() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");

        // TBBUG-009: the endpoint returned the User entities (password hash, token)
        MvcResult result = mockMvc.perform(get(API + "/grids/" + gridId + "/users").header("Authorization", creator))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isNotEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("password").doesNotContain("connectionToken");
    }

    @Test
    void updateGrid_onArchivedGrid_isConflictAndGridIsUnchanged() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");
        mockMvc.perform(archiveRequest(gridId, creator)).andExpect(status().isOk());

        // TBBUG-010: an archived grid is read-only
        mockMvc.perform(json(put(API + "/grids/" + gridId), gridBody("Renamed")).header("Authorization", creator))
                .andExpect(status().isConflict());
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("My grid"))
                .andExpect(jsonPath("$.cells", hasSize(9)));
    }

    @Test
    void anonymousPlayer_joinsWithPseudoAndPlaysWithGuestToken() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");

        String joined = joinAsGuest(JsonPath.read(grid, "$.shareURL"), "Toto", null);
        String guestToken = JsonPath.read(joined, "$.guestToken");
        assertThat(guestToken).isNotBlank();
        assertThat((Boolean) JsonPath.read(joined, "$.anonymous")).isTrue();
        String guest = "Bearer " + guestToken;

        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", guest))
                .andExpect(status().isOk());
        mockMvc.perform(get(API + "/grids/user").header("Authorization", guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids[*].id", hasItem((int) gridId)));
        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", guest))
                .andExpect(status().isOk());
        // the guest token is never visible in the participants list
        String participants = mockMvc.perform(get(API + "/grids/" + gridId + "/participations")
                .header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved[*].pseudo", hasItem("Toto")))
                .andReturn().getResponse().getContentAsString();
        assertThat(participants).doesNotContain(guestToken);

        // a guest cannot do what needs an account
        mockMvc.perform(json(post(API + "/grids"), gridBody("x")).header("Authorization", guest))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E002-account-required"));
        mockMvc.perform(delete(API + "/grids/" + gridId).header("Authorization", guest))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousPlayer_cannotOpenAGridTheyDidNotJoin() throws Exception {
        String grid = createGrid(newUser());
        String otherGrid = createGrid(newUser());
        String guestToken = JsonPath.read(joinAsGuest(JsonPath.read(grid, "$.shareURL"), "Toto", null), "$.guestToken");

        mockMvc.perform(get(API + "/grids/" + id(otherGrid, "$.id")).header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put(API + "/cells/" + id(otherGrid, "$.cells[0].id")), "{\"checked\":true}")
                .header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousPlayer_rejected_canJoinAgainWithTheOldGuestToken() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());

        String joined = joinAsGuest(shareURL, "Toto", null);
        String oldToken = JsonPath.read(joined, "$.guestToken");
        long participationId = id(joined, "$.id");
        mockMvc.perform(delete(API + "/grids/" + gridId + "/participations/" + participationId)
                .header("Authorization", creator))
                .andExpect(status().isNoContent());

        // review P1-1: the old guest token is unknown now, the player joins again with a new one
        String joinedAgain = joinAsGuest(shareURL, "Toto", oldToken);
        String newToken = JsonPath.read(joinedAgain, "$.guestToken");
        assertThat(newToken).isNotBlank().isNotEqualTo(oldToken);
        assertThat((String) JsonPath.read(joinedAgain, "$.status")).isEqualTo("PENDING");

        // the old token still gives no access to the other endpoints
        mockMvc.perform(get(API + "/grids/user").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
    }

    // --- TBBUG-028: the account session is ended, and the browser has older guest games ---

    private String joinWithBrowserGuestToken(String shareURL, String pseudo, String authorization, String guestToken)
            throws Exception {
        return mockMvc.perform(json(post(API + "/join/" + shareURL),
                        "{\"pseudo\":\"" + pseudo + "\",\"guestToken\":\"" + guestToken + "\"}")
                .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void join_endedAccountSession_keepsTheGuestTokenOfTheBrowser() throws Exception {
        String creator = newUser();
        String oldGrid = createGrid(creator);
        String newGrid = createGrid(creator);
        String guestToken = JsonPath.read(joinAsGuest(JsonPath.read(oldGrid, "$.shareURL"), "Toto", null), "$.guestToken");

        String joined = joinWithBrowserGuestToken(JsonPath.read(newGrid, "$.shareURL"), "Toto",
                "Bearer ended-session", guestToken);

        assertThat((String) JsonPath.read(joined, "$.guestToken")).isEqualTo(guestToken);
        // the old game and the new one are both available with the same token
        for (String grid : List.of(oldGrid, newGrid)) {
            mockMvc.perform(get(API + "/grids/" + id(grid, "$.id")).header("Authorization", "Bearer " + guestToken))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void join_validAccountSession_ignoresTheGuestTokenOfTheBrowser() throws Exception {
        String creator = newUser();
        String guestToken = JsonPath.read(
                joinAsGuest(JsonPath.read(createGrid(creator), "$.shareURL"), "Toto", null), "$.guestToken");

        String joined = joinWithBrowserGuestToken(JsonPath.read(createGrid(creator), "$.shareURL"), "Titi",
                newUser(), guestToken);

        assertThat((Boolean) JsonPath.read(joined, "$.anonymous")).isFalse();
        assertThat(joined).doesNotContain("guestToken");
    }

    @Test
    void join_unknownBrowserGuestToken_getsANewOne() throws Exception {
        String joined = joinWithBrowserGuestToken(JsonPath.read(createGrid(newUser()), "$.shareURL"), "Toto",
                "Bearer ended-session", "unknown-guest");

        assertThat((String) JsonPath.read(joined, "$.guestToken")).isNotBlank()
                .isNotEqualTo("unknown-guest").isNotEqualTo("ended-session");
    }

    @Test
    void join_accountTokenSentAsGuestToken_isNotAccepted() throws Exception {
        String accountToken = newUser().substring("Bearer ".length());

        String joined = joinWithBrowserGuestToken(JsonPath.read(createGrid(newUser()), "$.shareURL"), "Toto",
                "Bearer ended-session", accountToken);

        assertThat((Boolean) JsonPath.read(joined, "$.anonymous")).isTrue();
        assertThat((String) JsonPath.read(joined, "$.guestToken")).isNotEqualTo(accountToken);
    }

    @Test
    void join_unknownToken_withoutPseudo_isBadRequest() throws Exception {
        String grid = createGrid(newUser());
        mockMvc.perform(json(post(API + "/join/" + JsonPath.read(grid, "$.shareURL")), "{}")
                .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void join_pseudoAlreadyUsedInGrid_isConflict() throws Exception {
        String grid = createGrid(newUser());
        String shareURL = JsonPath.read(grid, "$.shareURL");
        joinAsGuest(shareURL, "Toto", null);

        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"toto\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E005-pseudo-used"))
                .andExpect(jsonPath("$.message").value("This pseudo is already used in this grid, please choose another one"));
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"toto\"}")
                .header("Authorization", newUser()))
                .andExpect(status().isConflict());
        // without a pseudo, an anonymous player cannot join
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E004-pseudo-required"));
    }

    @Test
    void register_linksTheGuestGamesPlayedWithTheSamePseudo() throws Exception {
        String grid1 = createGrid(newUser());
        String grid2 = createGrid(newUser());
        String guestToken = JsonPath.read(joinAsGuest(JsonPath.read(grid1, "$.shareURL"), "Toto", null), "$.guestToken");
        // same browser, other pseudo on another grid
        joinAsGuest(JsonPath.read(grid2, "$.shareURL"), "Titi", guestToken);

        String username = uniqueName("linked");
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\",\"guestToken\":\"" + guestToken
                + "\",\"pseudo\":\"Toto\"}";
        MvcResult result = mockMvc.perform(json(post(API + "/users/register"), body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkedParticipations").value(1))
                .andReturn();
        String user = "Bearer " + JsonPath.read(result.getResponse().getContentAsString(), "$.connectionToken");

        mockMvc.perform(get(API + "/grids/user").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids", hasSize(1)))
                .andExpect(jsonPath("$.grids[0].id").value((int) id(grid1, "$.id")));
        // the other game stays with the guest token
        mockMvc.perform(get(API + "/grids/user").header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids", hasSize(1)))
                .andExpect(jsonPath("$.grids[0].id").value((int) id(grid2, "$.id")));
    }

    // --- TB-22: kick and ban a player ---

    private MockHttpServletRequestBuilder kickRequest(long gridId, long participationId, String token) {
        return put(API + "/grids/" + gridId + "/participations/" + participationId + "/kick")
                .header("Authorization", token);
    }

    private MockHttpServletRequestBuilder banRequest(long gridId, long participationId, String token) {
        return put(API + "/grids/" + gridId + "/participations/" + participationId + "/ban")
                .header("Authorization", token);
    }

    private MockHttpServletRequestBuilder approveRequest(long gridId, long participationId, String token) {
        return put(API + "/grids/" + gridId + "/participations/" + participationId + "/approve")
                .header("Authorization", token);
    }

    /** The player joins the grid (in APPROVAL mode) and the creator approves them. Returns the participation id. */
    private long joinAndApprove(String creator, long gridId, String shareURL, String player) throws Exception {
        long participationId = id(join(player, shareURL), "$.id");
        mockMvc.perform(approveRequest(gridId, participationId, creator)).andExpect(status().isOk());
        return participationId;
    }

    @Test
    void kick_byCreator_revokesAccessAndNotifiesTheRoom() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        String player = newUser();
        long participationId = joinAndApprove(creator, gridId, JsonPath.read(grid, "$.shareURL"), player);
        clearInvocations(roomOperations);

        // only the creator can kick
        mockMvc.perform(kickRequest(gridId, participationId, player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E014-creator-only"));
        mockMvc.perform(kickRequest(gridId, participationId, creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("KICKED"));
        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", gridId));

        // the kicked player cannot see the grid, check a cell or see the participants any more
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(jsonPath("$.grids[0].participationStatus").value("KICKED"))
                .andExpect(jsonPath("$.grids[0].cells", hasSize(0)));
        // the kicked player is not in the participants list
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", creator))
                .andExpect(jsonPath("$.approved", hasSize(1)))
                .andExpect(jsonPath("$.approved[0].creator").value(true));

        // kicking again is a conflict
        mockMvc.perform(kickRequest(gridId, participationId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E030-participation-not-approved"));
    }

    @Test
    void kick_inOpenMode_isRefused() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String player = newUser();
        long participationId = id(join(player, JsonPath.read(grid, "$.shareURL")), "$.id");

        mockMvc.perform(kickRequest(gridId, participationId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E031-kick-needs-approval-mode"));
        // the player still has access
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isOk());
    }

    @Test
    void kick_unknownParticipationOrCreatorOrPending_isRefused() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        String otherGrid = createGrid(newUser());
        long otherParticipationId = id(join(newUser(), JsonPath.read(otherGrid, "$.shareURL")), "$.id");

        mockMvc.perform(kickRequest(gridId, 999999L, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E012-participation-not-found"));
        // a participation of another grid is not found in this grid
        mockMvc.perform(kickRequest(gridId, otherParticipationId, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E012-participation-not-found"));
        mockMvc.perform(kickRequest(999999L, otherParticipationId, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E010-grid-not-found"));

        // the creator cannot kick themselves
        String participants = mockMvc.perform(get(API + "/grids/" + gridId + "/participations")
                .header("Authorization", creator)).andReturn().getResponse().getContentAsString();
        long creatorParticipationId = id(participants, "$.approved[0].id");
        mockMvc.perform(kickRequest(gridId, creatorParticipationId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E029-creator-not-kickable"));

        // a pending request is rejected, not kicked
        long pendingId = id(join(newUser(), JsonPath.read(grid, "$.shareURL")), "$.id");
        mockMvc.perform(kickRequest(gridId, pendingId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E030-participation-not-approved"));
    }

    @Test
    void kickedPlayer_joinsAgainWithTheCurrentJoinMode() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        String player = newUser();
        long participationId = joinAndApprove(creator, gridId, shareURL, player);
        mockMvc.perform(kickRequest(gridId, participationId, creator)).andExpect(status().isOk());

        // APPROVAL mode: the kicked player asks to join again and must be approved again
        String rejoined = join(player, shareURL);
        assertThat(id(rejoined, "$.id")).isEqualTo(participationId);
        assertThat((String) JsonPath.read(rejoined, "$.status")).isEqualTo("PENDING");
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(approveRequest(gridId, participationId, creator)).andExpect(status().isOk());
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isOk());

        // the grid is switched to OPEN mode after the kick: re-join follows the current join mode
        mockMvc.perform(kickRequest(gridId, participationId, creator)).andExpect(status().isOk());
        mockMvc.perform(joinModeRequest(gridId, "OPEN", creator)).andExpect(status().isOk());
        assertThat((String) JsonPath.read(join(player, shareURL), "$.status")).isEqualTo("APPROVED");
    }

    @Test
    void kick_anonymousPlayer_removesTheirSocketsFromTheRoom() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        String joined = joinAsGuest(JsonPath.read(grid, "$.shareURL"), uniqueName("Guest"), null);
        String guestToken = JsonPath.read(joined, "$.guestToken");
        mockMvc.perform(approveRequest(gridId, id(joined, "$.id"), creator)).andExpect(status().isOk());
        SocketIOClient kickedSocket = mock(SocketIOClient.class);
        when(kickedSocket.get("requester")).thenReturn(Requester.ofGuest(TokenHasher.hash(guestToken)));
        SocketIOClient otherSocket = mock(SocketIOClient.class);
        when(otherSocket.get("requester")).thenReturn(Requester.ofGuest("someone-else"));
        when(roomOperations.getClients()).thenReturn(List.of(kickedSocket, otherSocket));

        mockMvc.perform(kickRequest(gridId, id(joined, "$.id"), creator)).andExpect(status().isOk());

        verify(kickedSocket).sendEvent("grid:kicked", Map.of("gridId", gridId));
        verify(kickedSocket).leaveRoom("grid:" + gridId);
        verify(otherSocket, never()).leaveRoom(anyString());
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void kick_onArchivedGrid_isAllowed() throws Exception {
        // like approve, moderation still works on an archived grid
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        long participationId = joinAndApprove(creator, gridId, JsonPath.read(grid, "$.shareURL"), newUser());
        mockMvc.perform(archiveRequest(gridId, creator)).andExpect(status().isOk());

        mockMvc.perform(kickRequest(gridId, participationId, creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("KICKED"));
    }

    @Test
    void ban_inOpenMode_revokesAccessForever() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        String player = newUser();
        long participationId = id(join(player, shareURL), "$.id");
        clearInvocations(roomOperations);

        // only the creator can ban
        mockMvc.perform(banRequest(gridId, participationId, player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E014-creator-only"));
        mockMvc.perform(banRequest(gridId, participationId, creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BANNED"));
        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", gridId));

        // the banned player loses access like a kicked player
        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", player))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(jsonPath("$.grids[0].participationStatus").value("BANNED"))
                .andExpect(jsonPath("$.grids[0].cells", hasSize(0)));
        mockMvc.perform(get(API + "/grids/" + gridId + "/participations").header("Authorization", creator))
                .andExpect(jsonPath("$.approved", hasSize(1)))
                .andExpect(jsonPath("$.pending", hasSize(0)));

        // the banned player can never join again, in both modes
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"Again\"}").header("Authorization", player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E018-player-removed"));
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"Again\"}").header("Authorization", player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E018-player-removed"));

        // banning again is a conflict
        mockMvc.perform(banRequest(gridId, participationId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E032-participation-already-banned"));
    }

    @Test
    void ban_inApprovalMode_worksOnPendingAndKickedParticipations() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        mockMvc.perform(joinModeRequest(gridId, "APPROVAL", creator)).andExpect(status().isOk());

        long pendingId = id(join(newUser(), shareURL), "$.id");
        mockMvc.perform(banRequest(gridId, pendingId, creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BANNED"));
        // a banned participation cannot be approved nor kicked
        mockMvc.perform(approveRequest(gridId, pendingId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E020-participation-not-pending"));
        mockMvc.perform(kickRequest(gridId, pendingId, creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E030-participation-not-approved"));

        String player = newUser();
        long kickedId = joinAndApprove(creator, gridId, shareURL, player);
        mockMvc.perform(kickRequest(gridId, kickedId, creator)).andExpect(status().isOk());
        mockMvc.perform(banRequest(gridId, kickedId, creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BANNED"));
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"Again\"}").header("Authorization", player))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E018-player-removed"));
    }

    @Test
    void ban_unknownParticipationOrCreator_isRefused() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String otherGrid = createGrid(newUser());
        long otherParticipationId = id(join(newUser(), JsonPath.read(otherGrid, "$.shareURL")), "$.id");

        mockMvc.perform(banRequest(gridId, 999999L, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E012-participation-not-found"));
        mockMvc.perform(banRequest(gridId, otherParticipationId, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E012-participation-not-found"));
        mockMvc.perform(banRequest(999999L, otherParticipationId, creator))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E010-grid-not-found"));

        // the creator cannot ban themselves
        String participants = mockMvc.perform(get(API + "/grids/" + gridId + "/participations")
                .header("Authorization", creator)).andReturn().getResponse().getContentAsString();
        mockMvc.perform(banRequest(gridId, id(participants, "$.approved[0].id"), creator))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E029-creator-not-kickable"));
    }

    @Test
    void ban_anonymousPlayer_sendsGridBannedToTheirSockets() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        String shareURL = JsonPath.read(grid, "$.shareURL");
        String pseudo = uniqueName("Guest");
        String joined = joinAsGuest(shareURL, pseudo, null);
        String guestToken = JsonPath.read(joined, "$.guestToken");
        SocketIOClient bannedSocket = mock(SocketIOClient.class);
        when(bannedSocket.get("requester")).thenReturn(Requester.ofGuest(TokenHasher.hash(guestToken)));
        SocketIOClient otherSocket = mock(SocketIOClient.class);
        when(otherSocket.get("requester")).thenReturn(Requester.ofGuest("someone-else"));
        when(roomOperations.getClients()).thenReturn(List.of(bannedSocket, otherSocket));

        mockMvc.perform(banRequest(gridId, id(joined, "$.id"), creator)).andExpect(status().isOk());

        verify(bannedSocket).sendEvent("grid:banned", Map.of("gridId", gridId));
        verify(bannedSocket, never()).sendEvent(eq("grid:kicked"), any());
        verify(bannedSocket).leaveRoom("grid:" + gridId);
        verify(otherSocket, never()).leaveRoom(anyString());
        // the guest cannot join again with the same browser
        mockMvc.perform(json(post(API + "/join/" + shareURL), "{\"pseudo\":\"" + pseudo + "\"}")
                .header("Authorization", "Bearer " + guestToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E018-player-removed"));
    }

    // --- cell order (TB-20) ---

    private static String gridBodyWithOrder(String cellOrder) {
        return gridBody("My grid").replaceFirst("\\{", "{\"cellOrder\":\"" + cellOrder + "\",");
    }

    private List<Integer> displayOrder(long gridId, String token) throws Exception {
        String response = mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.displayOrder");
    }

    @Test
    void cellOrder_isFixedByDefault() throws Exception {
        String creator = newUser();
        String grid = createGrid(creator);

        assertThat(JsonPath.<String>read(grid, "$.cellOrder")).isEqualTo("FIXED");
        assertThat(displayOrder(id(grid, "$.id"), creator)).isNull();
    }

    @Test
    void randomCellOrder_isStableAndDifferentForEachPlayer() throws Exception {
        String creator = newUser();
        String grid = mockMvc.perform(json(post(API + "/grids"), gridBodyWithOrder("RANDOM"))
                .header("Authorization", creator))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cellOrder").value("RANDOM"))
                .andReturn().getResponse().getContentAsString();
        long gridId = id(grid, "$.id");
        String player = newUser();
        join(player, JsonPath.read(grid, "$.shareURL"));

        List<Integer> creatorOrder = displayOrder(gridId, creator);
        List<Integer> playerOrder = displayOrder(gridId, player);

        assertThat(creatorOrder).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(playerOrder).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7, 8, 9).isNotEqualTo(creatorOrder);
        assertThat(displayOrder(gridId, player)).isEqualTo(playerOrder);
        // the dashboard gives the same order, because the play page can open the grid from it
        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids[0].displayOrder").value(playerOrder));
    }

    @Test
    void updateGrid_changesTheCellOrder_onlyWhenItIsSent() throws Exception {
        String creator = newUser();
        long gridId = id(createGrid(creator), "$.id");
        String cellsBody = "\"name\":\"n\",\"size\":3,\"cells\":[{\"id\":%d,\"content\":\"c\",\"position\":1}]}";
        String response = mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", creator))
                .andReturn().getResponse().getContentAsString();
        String update = String.format(cellsBody, id(response, "$.cells[0].id"));

        mockMvc.perform(json(put(API + "/grids/" + gridId), "{\"cellOrder\":\"RANDOM\"," + update)
                .header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cellOrder").value("RANDOM"));
        mockMvc.perform(json(put(API + "/grids/" + gridId), "{" + update).header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cellOrder").value("RANDOM"));
        mockMvc.perform(json(put(API + "/grids/" + gridId), "{\"cellOrder\":\"FIXED\"," + update)
                .header("Authorization", newUser()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E014-creator-only"));
        mockMvc.perform(json(put(API + "/grids/" + gridId), "{\"cellOrder\":\"WHATEVER\"," + update)
                .header("Authorization", creator))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E028-invalid-request"));
        assertThat(displayOrder(gridId, creator)).hasSize(9);
    }

    @Test
    void randomCellOrder_isNotSentToAPendingPlayer() throws Exception {
        String creator = newUser();
        String grid = mockMvc.perform(json(post(API + "/grids"), gridBodyWithOrder("RANDOM"))
                .header("Authorization", creator))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(joinModeRequest(id(grid, "$.id"), "APPROVAL", creator)).andExpect(status().isOk());
        String player = newUser();
        join(player, JsonPath.read(grid, "$.shareURL"));

        mockMvc.perform(get(API + "/grids/user").header("Authorization", player))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids[0].participationStatus").value("PENDING"))
                .andExpect(jsonPath("$.grids[0].displayOrder").value(nullValue()));
    }

    @Test
    void cellOrder_isLockedWhenTheGameIsStarted() throws Exception {
        String creator = newUser();
        String grid = mockMvc.perform(json(post(API + "/grids"), gridBodyWithOrder("RANDOM"))
                .header("Authorization", creator))
                .andReturn().getResponse().getContentAsString();
        long gridId = id(grid, "$.id");
        long cellId = id(grid, "$.cells[0].id");
        List<Integer> order = displayOrder(gridId, creator);
        String update = "{\"name\":\"%s\",\"size\":%d,\"cellOrder\":\"%s\",\"cells\":[{\"id\":" + cellId
                + ",\"content\":\"c\",\"position\":1,\"isChecked\":%b}]}";

        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":true}").header("Authorization", creator))
                .andExpect(status().isOk());

        // neither the mode nor the size, which gives another random order
        for (String body : List.of(String.format(update, "n", 3, "FIXED", true),
                String.format(update, "n", 4, "RANDOM", true),
                // the update cannot un-check the cells to go around the lock
                String.format(update, "n", 3, "FIXED", false))) {
            mockMvc.perform(json(put(API + "/grids/" + gridId), body).header("Authorization", creator))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("E040-cell-order-locked"));
        }
        // the rest of the grid can still be edited, and nothing moved
        mockMvc.perform(json(put(API + "/grids/" + gridId), String.format(update, "New name", 3, "RANDOM", true))
                .header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New name"));
        assertThat(displayOrder(gridId, creator)).isEqualTo(order);

        // no checked cell any more: the game is not started
        mockMvc.perform(json(put(API + "/cells/" + cellId), "{\"checked\":false}").header("Authorization", creator))
                .andExpect(status().isOk());
        mockMvc.perform(json(put(API + "/grids/" + gridId), String.format(update, "n", 3, "FIXED", false))
                .header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cellOrder").value("FIXED"));
    }

    @Test
    void updateGrid_keepsTheChecksMadeSinceTheEditorWasOpened() throws Exception {
        // TBBUG-016
        String creator = newUser();
        String grid = createGrid(creator);
        long gridId = id(grid, "$.id");
        long checkedCell = id(grid, "$.cells[0].id");
        long otherCell = id(grid, "$.cells[1].id");
        mockMvc.perform(json(put(API + "/cells/" + checkedCell), "{\"checked\":true}")
                .header("Authorization", creator))
                .andExpect(status().isOk());

        // the editor sends the state of the cells before the check; an update cannot check a cell either
        String body = "{\"name\":\"n\",\"size\":3,\"cells\":["
                + "{\"id\":" + checkedCell + ",\"content\":\"new text\",\"position\":1,\"isChecked\":false},"
                + "{\"id\":" + otherCell + ",\"content\":\"c2\",\"position\":2,\"isChecked\":true}]}";
        mockMvc.perform(json(put(API + "/grids/" + gridId), body).header("Authorization", creator))
                .andExpect(status().isOk());

        mockMvc.perform(get(API + "/grids/" + gridId).header("Authorization", creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cells[?(@.id == " + checkedCell + ")].content").value("new text"))
                .andExpect(jsonPath("$.cells[?(@.id == " + checkedCell + ")].isChecked").value(true))
                .andExpect(jsonPath("$.cells[?(@.id == " + otherCell + ")].isChecked").value(false));
    }
}
