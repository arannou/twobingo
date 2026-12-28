package com.twobingo.service;

import com.twobingo.model.CleanupRun;
import com.twobingo.model.Grid;
import com.twobingo.repository.CleanupRunRepository;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import com.twobingo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** TB-16: when the cleanup runs, and what happens when a deletion fails. The deletions are in CleanupApiTest. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CleanupServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 25, 4, 0);

    @Mock
    private GridRepository gridRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ParticipationRepository participationRepository;
    @Mock
    private CleanupRunRepository cleanupRunRepository;
    @Mock
    private GridSyncService gridSyncService;

    @BeforeEach
    void setUp() {
        when(cleanupRunRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    private CleanupService service(boolean enabled) {
        return new CleanupService(gridRepository, userRepository, participationRepository, cleanupRunRepository,
                gridSyncService, TransactionOperations.withoutTransaction(),
                Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC), enabled);
    }

    private static Grid grid(long id) {
        Grid grid = new Grid();
        grid.setId(id);
        return grid;
    }

    @Test
    void automaticCleanup_runsAndIsSaved() {
        CleanupRun run = service(true).runAutomatically().orElseThrow();

        assertThat(run.isAutomatic()).isTrue();
        assertThat(run.getRunAt()).isEqualTo(NOW);
        verify(cleanupRunRepository).existsByAutomaticTrueAndRunAtGreaterThanEqual(LocalDateTime.of(2026, 12, 25, 0, 0));
        verify(gridRepository).findArchivedInactiveSince(NOW.minusMonths(12));
        verify(userRepository).findInactiveSince(NOW.minusYears(2));
    }

    @Test
    void automaticCleanup_runsOncePerDay() {
        when(cleanupRunRepository.existsByAutomaticTrueAndRunAtGreaterThanEqual(any())).thenReturn(true);

        assertThat(service(true).runAutomatically()).isEmpty();
        verifyNoInteractions(gridRepository, userRepository);
    }

    @Test
    void whenDisabled_theAutomaticCleanupDoesNothing_butTheAdminCanRunIt() {
        CleanupService service = service(false);

        assertThat(service.runAutomatically()).isEmpty();
        verifyNoInteractions(gridRepository, userRepository, cleanupRunRepository);

        assertThat(service.run(false).isAutomatic()).isFalse();
        verify(gridRepository).findArchivedInactiveSince(any());
    }

    @Test
    void aFailure_doesNotStopTheOtherDeletions() {
        Grid broken = grid(1);
        Grid old = grid(2);
        when(gridRepository.findArchivedInactiveSince(any())).thenReturn(List.of(broken, old));
        when(gridRepository.lockIfArchivedInactiveSince(eq(1L), any())).thenReturn(Optional.of(broken));
        when(gridRepository.lockIfArchivedInactiveSince(eq(2L), any())).thenReturn(Optional.of(old));
        doThrow(new IllegalStateException("database error")).when(gridRepository).delete(broken);

        CleanupRun run = service(true).run(true);

        assertThat(run.getDeletedGrids()).isEqualTo(1);
        assertThat(run.getFailures()).isEqualTo(1);
        verify(gridSyncService).notifyGridDeleted(2L);
        verify(gridSyncService, never()).notifyGridDeleted(1L);
    }

    @Test
    void aGridUsedSinceTheListWasRead_isKept() {
        when(gridRepository.findArchivedInactiveSince(any())).thenReturn(List.of(grid(1)));
        when(gridRepository.lockIfArchivedInactiveSince(eq(1L), any())).thenReturn(Optional.empty());

        assertThat(service(true).run(true).getDeletedGrids()).isZero();
        verify(gridRepository, never()).delete(any(Grid.class));
    }

    @Test
    void scheduler_aProblemDoesNotStopTheApplication() {
        CleanupService broken = mock(CleanupService.class);
        when(broken.runAutomatically()).thenThrow(new IllegalStateException("database error"));

        assertThatCode(() -> new CleanupScheduler(broken).cleanUp()).doesNotThrowAnyException();
        verify(broken).runAutomatically();
    }
}
