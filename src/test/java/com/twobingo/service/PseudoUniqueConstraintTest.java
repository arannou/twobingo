package com.twobingo.service;

import com.corundumstudio.socketio.SocketIOServer;
import com.twobingo.app.TwobingoApplication;
import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.model.Grid;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

/**
 * TBBUG-013: the database refuses a second participation with the same pseudo in a grid.
 * Runs on the in-memory H2 database, with the schema created by Liquibase.
 */
@SpringBootTest(classes = TwobingoApplication.class)
@ActiveProfiles("test")
class PseudoUniqueConstraintTest {

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private GridRepository gridRepository;

    @MockitoSpyBean
    private ParticipationRepository participationRepository;

    // RETURNS_MOCKS: the socket handler registers its listeners on a mocked namespace at startup
    @MockitoBean(answers = Answers.RETURNS_MOCKS)
    private SocketIOServer socketIOServer;

    @Test
    void joinGrid_samePseudoAtTheSameMoment_secondPlayerGetsConflict() throws Exception {
        Grid grid = new Grid();
        grid.setName("race grid");
        grid.setSize(3);
        grid.setJoinMode(JoinMode.OPEN);
        grid.setShareURL(UUID.randomUUID().toString());
        grid = gridRepository.save(grid);
        String shareURL = grid.getShareURL();

        // both players pass the check before any of them is saved
        doReturn(false).when(participationRepository).existsByGridAndPseudoKey(any(Grid.class), anyString());

        Participation first = participationService.joinGrid(shareURL, null, "Toto", "203.0.113.1");
        assertThat(first.getPseudoKey()).isEqualTo("toto");

        assertThatThrownBy(() -> participationService.joinGrid(shareURL, null, " toTO ", "203.0.113.1"))
                .isInstanceOf(ConflictException.class)
                .satisfies(e -> assertThat(((ConflictException) e).getErrorCode()).isEqualTo(ErrorCode.PSEUDO_USED));

        assertThat(participationRepository.findAll().stream()
                .filter(p -> p.getGrid().getId().equals(first.getGrid().getId()))).hasSize(1);
    }
}
