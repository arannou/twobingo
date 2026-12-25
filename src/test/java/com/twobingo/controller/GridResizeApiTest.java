package com.twobingo.controller;

import com.corundumstudio.socketio.SocketIOServer;
import com.jayway.jsonpath.JsonPath;
import com.twobingo.app.TwobingoApplication;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TBBUG-020: a smaller grid does not keep the cells outside of its new size. */
@SpringBootTest(classes = TwobingoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GridResizeApiTest {

    private static final String API = "/api/twobingo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    private String token;

    @BeforeEach
    void register() throws Exception {
        String address = UUID.randomUUID().toString();
        String answer = mockMvc.perform(post(API + "/users/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"user-" + address + "\",\"password\":\"grid-secret-1\"}")
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        token = "Bearer " + JsonPath.read(answer, "$.connectionToken");
    }

    private static String newCells(int from, int to) {
        return IntStream.rangeClosed(from, to)
                .mapToObj(position -> "{\"content\":\"c" + position + "\",\"position\":" + position + "}")
                .collect(Collectors.joining(","));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, int size, String cells) throws Exception {
        return mockMvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"g\",\"size\":" + size + ",\"cells\":[" + cells + "]}"));
    }

    private long createGrid(int size, String cells) throws Exception {
        String answer = send(post(API + "/grids"), size, cells).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(answer, "$.id").longValue();
    }

    private String savedCells(long gridId, int maxPosition) {
        return jdbc.query("SELECT id, position FROM cell WHERE grid_id = ? AND position <= ? ORDER BY position",
                (row, index) -> "{\"id\":" + row.getLong("id") + ",\"content\":\"c\",\"position\":"
                        + row.getInt("position") + "}", gridId, maxPosition)
                .stream().collect(Collectors.joining(","));
    }

    private List<Integer> positions(long gridId) {
        return jdbc.queryForList("SELECT position FROM cell WHERE grid_id = ? ORDER BY position", Integer.class, gridId);
    }

    private ResultActions checkFirstCell(long gridId) throws Exception {
        Long cellId = jdbc.queryForObject("SELECT id FROM cell WHERE grid_id = ? AND position = 1", Long.class, gridId);
        return mockMvc.perform(put(API + "/cells/" + cellId).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"checked\":true}"));
    }

    @Test
    void smallerGrid_deletesTheCellsOutside_andCanBeMadeBiggerAgain() throws Exception {
        long gridId = createGrid(3, newCells(1, 9));

        send(put(API + "/grids/" + gridId), 2, savedCells(gridId, 4)).andExpect(status().isOk())
                .andExpect(jsonPath("$.cells.length()").value(4));

        assertThat(positions(gridId)).containsExactly(1, 2, 3, 4);
        checkFirstCell(gridId).andExpect(status().isOk());

        send(put(API + "/grids/" + gridId), 3, savedCells(gridId, 4) + "," + newCells(5, 9))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cells.length()").value(9));

        assertThat(positions(gridId)).hasSize(9);
        assertThat(jdbc.queryForObject("SELECT is_checked FROM cell WHERE grid_id = ? AND position = 1", Boolean.class,
                gridId)).isTrue();
    }

    @Test
    void smallerGrid_canFillAnEmptyCellInTheSameUpdate() throws Exception {
        long gridId = createGrid(3, newCells(2, 9));

        send(put(API + "/grids/" + gridId), 2, savedCells(gridId, 4) + "," + newCells(1, 1))
                .andExpect(status().isOk());

        assertThat(positions(gridId)).containsExactly(1, 2, 3, 4);
    }

    @Test
    void smallerGrid_hiddenCellsDoNotCountAsFilled() throws Exception {
        // 4 cells with a content, but only 2 of them in the 2x2 grid
        long gridId = createGrid(3, newCells(1, 2) + "," + newCells(8, 9));

        send(put(API + "/grids/" + gridId), 2, savedCells(gridId, 4)).andExpect(status().isOk());

        checkFirstCell(gridId).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E033-grid-not-full"));
    }

    @Test
    void refusedUpdate_deletesNothing() throws Exception {
        long gridId = createGrid(3, newCells(1, 9));

        send(put(API + "/grids/" + gridId), 2, savedCells(gridId, 5)).andExpect(status().isBadRequest());

        assertThat(positions(gridId)).hasSize(9);
    }
}
