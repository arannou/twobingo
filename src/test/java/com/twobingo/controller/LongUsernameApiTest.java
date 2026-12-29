package com.twobingo.controller;

import com.corundumstudio.socketio.SocketIOServer;
import com.jayway.jsonpath.JsonPath;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.model.Grid;
import com.twobingo.model.Participation;
import com.twobingo.repository.CellRepository;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.service.GridSyncService;
import com.twobingo.service.SocketService;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TBBUG-027: a username can be longer than a pseudo, and a grid is never saved without the participation of its
 * creator. Runs on the in-memory H2 database, with the real transaction manager.
 */
@SpringBootTest(classes = TwobingoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LongUsernameApiTest {

    private static final String API = "/api/twobingo";
    private static final int MAX_PSEUDO_LENGTH = 100;
    private static final String EMOJI = "\uD83D\uDE00";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private GridRepository gridRepository;

    @Autowired
    private CellRepository cellRepository;

    @Autowired
    private DataSource dataSource;

    @MockitoSpyBean
    private ParticipationRepository participationRepository;

    @MockitoBean
    private SocketService socketService;

    // RETURNS_MOCKS: the socket handler registers its listeners on a mocked namespace at startup
    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private static MockHttpServletRequestBuilder json(String path, String body) {
        return post(API + path).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    /** A unique text of this length. */
    private static String text(int length) {
        return (UUID.randomUUID() + "x".repeat(length)).substring(0, length);
    }

    private String register(String username) throws Exception {
        String address = UUID.randomUUID().toString();
        String response = mockMvc.perform(
                json("/users/register", "{\"username\":\"" + username + "\",\"password\":\"grid-secret-1\"}")
                        .with(request -> {
                            request.setRemoteAddr(address);
                            return request;
                        }))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.connectionToken");
    }

    private ResultActions createGrid(String token, String name) throws Exception {
        return mockMvc.perform(json("/grids", "{\"name\":\"" + name
                + "\",\"size\":1,\"cells\":[{\"content\":\"c1\",\"checked\":false,\"position\":1}]}")
                .header("Authorization", token));
    }

    private ResultActions join(String token, String shareURL, String body) throws Exception {
        return mockMvc.perform(json("/join/" + shareURL, body).header("Authorization", token));
    }

    private List<String> pseudos(String token, long gridId) throws Exception {
        String response = mockMvc.perform(get(API + "/grids/" + gridId + "/participations")
                .header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(response, "$.approved[*].pseudo");
    }

    @Test
    void createGrid_withLongUsername_isCreatedAndListed() throws Exception {
        String username = text(255);
        String token = register(username);

        String grid = createGrid(token, "long username")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creatorUsername").value(username))
                .andExpect(jsonPath("$.cells[0].content").value("c1"))
                .andReturn().getResponse().getContentAsString();
        int gridId = JsonPath.read(grid, "$.id");

        mockMvc.perform(get(API + "/grids/user").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grids[*].id", contains(gridId)));
        assertThat(pseudos(token, gridId)).containsExactly(username.substring(0, MAX_PSEUDO_LENGTH));
    }

    @Test
    void createGrid_withUsernameOfTheMaximumPseudoLength_keepsIt() throws Exception {
        String username = text(MAX_PSEUDO_LENGTH);
        String token = register(username);

        String grid = createGrid(token, "maximum").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(pseudos(token, JsonPath.<Integer>read(grid, "$.id"))).containsExactly(username);
    }

    @Test
    void joinGrid_withoutPseudo_shortensTheUsername() throws Exception {
        String creator = register(text(20));
        String grid = createGrid(creator, "to join").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String shareURL = JsonPath.read(grid, "$.shareURL");
        // the emoji is at the limit: its first half is the 100th char
        String start = text(MAX_PSEUDO_LENGTH - 1);
        String player = register(start + EMOJI + "end");

        // a pseudo sent by the player is never shortened
        join(player, shareURL, "{\"pseudo\":\"" + "p".repeat(MAX_PSEUDO_LENGTH + 1) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Pseudo cannot be longer than 100 characters"));
        join(player, shareURL, "{}").andExpect(status().isOk());

        assertThat(pseudos(creator, JsonPath.<Integer>read(grid, "$.id"))).hasSize(2).contains(start);
    }

    @Test
    void createGrid_whenTheParticipationFails_savesNothing() throws Exception {
        String token = register(text(20));
        String name = "rollback-" + UUID.randomUUID();
        long cells = cellRepository.count();
        doThrow(new DataIntegrityViolationException("database error"))
                .when(participationRepository).save(any(Participation.class));

        createGrid(token, name).andExpect(status().isInternalServerError());

        assertThat(gridRepository.findAll()).extracting(Grid::getName).doesNotContain(name);
        assertThat(cellRepository.count()).isEqualTo(cells);
        verify(socketService, never()).notifyRoom(anyString(), anyString(), any());
    }

    @Test
    void createGrid_sendsGridUpdatedAfterTheCommit() throws Exception {
        String token = register(text(20));
        String name = "commit-" + UUID.randomUUID();
        List<Integer> visibleGrids = new ArrayList<>();
        doAnswer(invocation -> {
            // another connection only sees the committed rows
            try (Connection connection = dataSource.getConnection();
                    Statement sql = connection.createStatement();
                    ResultSet rows = sql.executeQuery("SELECT COUNT(*) FROM grid g JOIN participation p"
                            + " ON p.grid_id = g.id WHERE g.name = '" + name + "'")) {
                rows.next();
                visibleGrids.add(rows.getInt(1));
            }
            return null;
        }).when(socketService).notifyRoom(anyString(), eq(GridSyncService.EVENT_GRID_UPDATED), any());

        createGrid(token, name).andExpect(status().isCreated());

        assertThat(visibleGrids).containsExactly(1);
    }
}
