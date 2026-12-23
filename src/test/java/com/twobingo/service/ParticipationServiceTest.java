package com.twobingo.service;

import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.Grid;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.model.TokenHasher;
import com.twobingo.model.User;
import com.twobingo.repository.CellRepository;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    private static final String ADDRESS = "203.0.113.1";

    @Mock
    private GridRepository gridRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private CellRepository cellRepository;

    @Mock
    private GridSyncService gridSyncService;

    // the real limit: each test starts with new counters
    @Spy
    private AttemptLimitService attemptLimitService = new AttemptLimitService(Clock.systemUTC());

    @InjectMocks
    private ParticipationService participationService;

    private static User user(long id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        return user;
    }

    private static Grid grid(User creator, JoinMode mode) {
        Grid grid = new Grid();
        grid.setId(10L);
        grid.setCreator(creator);
        grid.setJoinMode(mode);
        grid.setShareURL("share-uuid");
        return grid;
    }

    private static Participation participation(long id, Grid grid, User user, ParticipationStatus status) {
        Participation p = new Participation(grid, user, user.getUsername(), status);
        p.setId(id);
        return p;
    }

    @Test
    void joinGrid_openMode_createsApprovedParticipationWithColor() throws Exception {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        User player = user(2L);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player)).thenReturn(Optional.empty());
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.joinGrid("share-uuid", Requester.ofUser(player), "  Bob ", ADDRESS);

        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.APPROVED);
        assertThat(result.getPseudo()).isEqualTo("Bob");
        assertThat(result.getColor()).isNotBlank();
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void joinGrid_approvalMode_createsPendingParticipation() throws Exception {
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        User player = user(2L);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player)).thenReturn(Optional.empty());
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.joinGrid("share-uuid", Requester.ofUser(player), null, ADDRESS);

        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.PENDING);
        assertThat(result.getPseudo()).isEqualTo("user2");
    }

    @Test
    void joinGrid_kickedUser_inApprovalMode_isPendingAgain() throws Exception {
        // TB-22: the kicked player must be approved again
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        User player = user(2L);
        Participation kicked = participation(3L, grid, player, ParticipationStatus.KICKED);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player)).thenReturn(Optional.of(kicked));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.joinGrid("share-uuid", Requester.ofUser(player), "Other", ADDRESS);

        assertThat(result).isSameAs(kicked);
        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.PENDING);
        // the pseudo of the participation is kept
        assertThat(result.getPseudo()).isEqualTo("user2");
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void joinGrid_kickedUser_inOpenMode_isApprovedAgain() throws Exception {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        User player = user(2L);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player))
                .thenReturn(Optional.of(participation(3L, grid, player, ParticipationStatus.KICKED)));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(participationService.joinGrid("share-uuid", Requester.ofUser(player), null, ADDRESS).getStatus())
                .isEqualTo(ParticipationStatus.APPROVED);
    }

    @Test
    void joinGrid_bannedUser_isAlwaysRefused() {
        // TB-22: a banned player can never join again, in both join modes
        User player = user(2L);
        for (JoinMode mode : JoinMode.values()) {
            Grid grid = grid(user(1L), mode);
            when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
            when(participationRepository.findFirstByGridAndUseraccount(grid, player))
                    .thenReturn(Optional.of(participation(3L, grid, player, ParticipationStatus.BANNED)));

            assertThatThrownBy(() -> participationService.joinGrid("share-uuid", Requester.ofUser(player), "New", ADDRESS))
                    .isInstanceOf(ForbiddenException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_REMOVED);
        }
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void joinGrid_bannedGuest_isRefused() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        Participation banned = guestParticipation(3L, grid, "Toto", "guest");
        banned.setStatus(ParticipationStatus.BANNED);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "guest")).thenReturn(Optional.of(banned));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", Requester.ofGuest("guest"), "Toto", ADDRESS))
                .extracting("errorCode").isEqualTo(ErrorCode.PLAYER_REMOVED);
    }

    @Test
    void joinGrid_kickedUser_onArchivedGrid_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        grid.setIsArchived(true);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", Requester.ofUser(user(2L)), null, ADDRESS))
                .isInstanceOf(ForbiddenException.class);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    // --- TB-22: kick ---

    @Test
    void kick_byCreator_kicksAndRemovesThePlayerSockets() throws Exception {
        User creator = user(1L);
        User player = user(2L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, player, ParticipationStatus.APPROVED)));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.kick(10L, 5L, creator);

        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.KICKED);
        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(gridSyncService);
        inOrder.verify(gridSyncService).removePlayerFromGrid(10L, Requester.ofUser(player), GridSyncService.EVENT_GRID_KICKED);
        inOrder.verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void kick_anonymousPlayer_removesTheSocketsOfTheGuestToken() throws Exception {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(guestParticipation(5L, grid, "Toto", "guest")));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        participationService.kick(10L, 5L, creator);

        verify(gridSyncService).removePlayerFromGrid(10L, Requester.ofGuest(TokenHasher.hash("guest")), GridSyncService.EVENT_GRID_KICKED);
    }

    @Test
    void kick_byNonCreator_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, user(2L)))
                .isInstanceOf(ForbiddenException.class);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void kick_participationOfAnotherGrid_isNotFound() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        Grid otherGrid = grid(user(3L), JoinMode.OPEN);
        otherGrid.setId(11L);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, otherGrid, user(2L), ParticipationStatus.APPROVED)));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, creator))
                .isInstanceOf(NotFoundException.class);
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void kick_creatorParticipation_isConflict() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, creator, ParticipationStatus.APPROVED)));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, creator))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CREATOR_NOT_KICKABLE);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void kick_kickedOrPendingParticipation_isConflict() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, user(2L), ParticipationStatus.KICKED)));
        when(participationRepository.findById(6L))
                .thenReturn(Optional.of(participation(6L, grid, user(3L), ParticipationStatus.PENDING)));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, creator))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PARTICIPATION_NOT_APPROVED);
        assertThatThrownBy(() -> participationService.kick(10L, 6L, creator))
                .isInstanceOf(ConflictException.class);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void kick_inOpenMode_isConflict() {
        // TB-22: in OPEN mode the creator must ban the player
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, user(2L), ParticipationStatus.APPROVED)));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, creator))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.KICK_NEEDS_APPROVAL_MODE);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    // --- TB-22: ban ---

    @Test
    void ban_approvedPendingOrKickedParticipation_inBothModes_bansAndRemovesThePlayerSockets() throws Exception {
        User creator = user(1L);
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));
        long id = 5L;
        for (JoinMode mode : JoinMode.values()) {
            for (ParticipationStatus status : List.of(ParticipationStatus.APPROVED, ParticipationStatus.PENDING,
                    ParticipationStatus.KICKED)) {
                Grid grid = grid(creator, mode);
                User player = user(id);
                when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
                when(participationRepository.findById(id))
                        .thenReturn(Optional.of(participation(id, grid, player, status)));

                Participation result = participationService.ban(10L, id, creator);

                assertThat(result.getStatus()).isEqualTo(ParticipationStatus.BANNED);
                org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(gridSyncService);
                inOrder.verify(gridSyncService)
                        .removePlayerFromGrid(10L, Requester.ofUser(player), GridSyncService.EVENT_GRID_BANNED);
                inOrder.verify(gridSyncService).notifyGridUpdated(10L);
                id++;
            }
        }
    }

    @Test
    void ban_anonymousPlayer_removesTheSocketsOfTheGuestToken() throws Exception {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(guestParticipation(5L, grid, "Toto", "guest")));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        participationService.ban(10L, 5L, creator);

        verify(gridSyncService).removePlayerFromGrid(10L, Requester.ofGuest(TokenHasher.hash("guest")), GridSyncService.EVENT_GRID_BANNED);
    }

    @Test
    void ban_byNonCreator_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.ban(10L, 5L, user(2L)))
                .isInstanceOf(ForbiddenException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CREATOR_ONLY);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void ban_unknownGridOrParticipation_isNotFound() {
        User creator = user(1L);
        when(gridRepository.findById(99L)).thenReturn(Optional.empty());
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid(creator, JoinMode.OPEN)));
        when(participationRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participationService.ban(99L, 5L, creator))
                .extracting("errorCode").isEqualTo(ErrorCode.GRID_NOT_FOUND);
        assertThatThrownBy(() -> participationService.ban(10L, 5L, creator))
                .extracting("errorCode").isEqualTo(ErrorCode.PARTICIPATION_NOT_FOUND);
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void ban_creatorParticipation_isConflict() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, creator, ParticipationStatus.APPROVED)));

        assertThatThrownBy(() -> participationService.ban(10L, 5L, creator))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CREATOR_NOT_KICKABLE);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void ban_bannedParticipation_isConflict() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, user(2L), ParticipationStatus.BANNED)));

        assertThatThrownBy(() -> participationService.ban(10L, 5L, creator))
                .isInstanceOf(ConflictException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PARTICIPATION_ALREADY_BANNED);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void kick_bannedParticipation_isConflict() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, user(2L), ParticipationStatus.BANNED)));

        assertThatThrownBy(() -> participationService.kick(10L, 5L, creator))
                .extracting("errorCode").isEqualTo(ErrorCode.PARTICIPATION_NOT_APPROVED);
    }

    @Test
    void requester_isSamePlayer_comparesUserIdsOrGuestTokens() {
        assertThat(Requester.ofUser(user(2L)).isSamePlayer(Requester.ofUser(user(2L)))).isTrue();
        assertThat(Requester.ofUser(user(2L)).isSamePlayer(Requester.ofUser(user(3L)))).isFalse();
        assertThat(Requester.ofGuest("a").isSamePlayer(Requester.ofGuest("a"))).isTrue();
        assertThat(Requester.ofGuest("a").isSamePlayer(Requester.ofGuest("b"))).isFalse();
        assertThat(Requester.ofGuest("a").isSamePlayer(Requester.ofUser(user(2L)))).isFalse();
        assertThat(Requester.ofGuest("a").isSamePlayer(null)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void getParticipants_creatorSeesApprovedAndPending() throws Exception {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findByGrid(grid)).thenReturn(List.of(
                participation(1L, grid, creator, ParticipationStatus.APPROVED),
                participation(2L, grid, user(2L), ParticipationStatus.PENDING),
                participation(3L, grid, user(3L), ParticipationStatus.KICKED)));

        Map<String, Object> result = participationService.getParticipants(10L, Requester.ofUser(creator));

        assertThat((List<Map<String, Object>>) result.get("approved")).extracting(m -> m.get("pseudo"))
                .containsExactly("user1");
        // TB-22: the frontend hides the kick button of the creator
        assertThat((List<Map<String, Object>>) result.get("approved")).extracting(m -> m.get("creator"))
                .containsExactly(true);
        assertThat((List<Map<String, Object>>) result.get("pending")).extracting(m -> m.get("creator"))
                .containsExactly(false);
        assertThat((List<Map<String, Object>>) result.get("pending")).extracting(m -> m.get("pseudo"))
                .containsExactly("user2");
    }

    @Test
    void getParticipants_approvedPlayerDoesNotSeePending() throws Exception {
        User creator = user(1L);
        User player = user(2L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        Participation own = participation(2L, grid, player, ParticipationStatus.APPROVED);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player)).thenReturn(Optional.of(own));
        when(participationRepository.findByGrid(grid)).thenReturn(List.of(
                own, participation(3L, grid, user(3L), ParticipationStatus.PENDING)));

        Map<String, Object> result = participationService.getParticipants(10L, Requester.ofUser(player));

        assertThat((List<?>) result.get("approved")).hasSize(1);
        assertThat((List<?>) result.get("pending")).isEmpty();
    }

    @Test
    void getParticipants_pendingPlayerIsForbidden() {
        User player = user(2L);
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player))
                .thenReturn(Optional.of(participation(2L, grid, player, ParticipationStatus.PENDING)));

        assertThatThrownBy(() -> participationService.getParticipants(10L, Requester.ofUser(player)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void approve_byCreator_approvesPendingParticipation() throws Exception {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        Participation pending = participation(5L, grid, user(2L), ParticipationStatus.PENDING);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L)).thenReturn(Optional.of(pending));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(participationService.approve(10L, 5L, creator).getStatus())
                .isEqualTo(ParticipationStatus.APPROVED);
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void approve_byNonCreator_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.approve(10L, 5L, user(2L)))
                .isInstanceOf(ForbiddenException.class);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void reject_byCreator_deletesPendingParticipation() throws Exception {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        Participation pending = participation(5L, grid, user(2L), ParticipationStatus.PENDING);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L)).thenReturn(Optional.of(pending));

        participationService.reject(10L, 5L, creator);

        verify(participationRepository).delete(pending);
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void reject_byNonCreator_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.reject(10L, 5L, user(2L)))
                .isInstanceOf(ForbiddenException.class);
        verify(participationRepository, never()).delete(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void createParticipation_withoutUserAndGuestToken_isRejected() {
        Participation noUser = new Participation(grid(user(1L), JoinMode.OPEN), "pseudo", ParticipationStatus.APPROVED);

        assertThatThrownBy(() -> participationService.createParticipation(noUser))
                .isInstanceOf(IllegalArgumentException.class);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void joinGrid_unknownShareURL_throwsNotFound() {
        when(gridRepository.findByShareURL("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participationService.joinGrid("unknown", Requester.ofUser(user(2L)), null, ADDRESS))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void joinGrid_existingParticipation_isReturnedWithoutCreatingANewOne() throws Exception {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        User player = user(2L);
        Participation existing = participation(3L, grid, player, ParticipationStatus.PENDING);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndUseraccount(grid, player)).thenReturn(Optional.of(existing));

        assertThat(participationService.joinGrid("share-uuid", Requester.ofUser(player), "other", ADDRESS)).isSameAs(existing);
        verify(participationRepository, never()).save(any(Participation.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void getParticipants_unknownGrid_throwsNotFound() {
        when(gridRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> participationService.getParticipants(99L, Requester.ofUser(user(1L))))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void approve_alreadyApprovedParticipation_isRejected() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, grid, user(2L), ParticipationStatus.APPROVED)));

        assertThatThrownBy(() -> participationService.approve(10L, 5L, creator))
                .isInstanceOf(ConflictException.class);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void approve_participationOfAnotherGrid_throwsNotFound() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.APPROVAL);
        Grid otherGrid = grid(creator, JoinMode.APPROVAL);
        otherGrid.setId(11L);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findById(5L))
                .thenReturn(Optional.of(participation(5L, otherGrid, user(2L), ParticipationStatus.PENDING)));

        assertThatThrownBy(() -> participationService.approve(10L, 5L, creator))
                .isInstanceOf(NotFoundException.class);
    }

    // ---- TB-10: anonymous players ----

    private static Participation guestParticipation(long id, Grid grid, String pseudo, String guestToken) {
        Participation p = new Participation(grid, pseudo, ParticipationStatus.APPROVED);
        p.setId(id);
        p.setGuestToken(guestToken);
        return p;
    }

    @Test
    void joinGrid_withoutRequester_createsGuestParticipationWithNewToken() throws Exception {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.joinGrid("share-uuid", null, " Toto ", ADDRESS);

        assertThat(result.isAnonymous()).isTrue();
        assertThat(result.getPseudo()).isEqualTo("Toto");
        assertThat(result.getGuestToken()).hasSize(36);
        assertThat(result.getGuestTokenHash()).isEqualTo(TokenHasher.hash(result.getGuestToken()));
        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.APPROVED);
    }

    @Test
    void joinGrid_knownGuest_reusesTheGuestTokenOnAnotherGrid() throws Exception {
        Grid grid = grid(user(1L), JoinMode.APPROVAL);
        Requester guest = Requester.ofGuest("guest-token-hash");
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "guest-token-hash")).thenReturn(Optional.empty());
        when(participationRepository.save(any(Participation.class))).thenAnswer(i -> i.getArgument(0));

        Participation result = participationService.joinGrid("share-uuid", guest, "Toto", ADDRESS);

        assertThat(result.getGuestTokenHash()).isEqualTo("guest-token-hash");
        assertThat(result.getStatus()).isEqualTo(ParticipationStatus.PENDING);
    }

    @Test
    void joinGrid_guestWithoutPseudo_isRejected() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", null, "  ", ADDRESS))
                .isInstanceOf(ValidationException.class);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void joinGrid_pseudoAlreadyUsedInGrid_isConflict() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.existsByGridAndPseudoKey(grid, "user1")).thenReturn(true);

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", null, "user1", ADDRESS))
                .isInstanceOf(ConflictException.class);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void joinGrid_pseudoIsCheckedWithItsKey() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.existsByGridAndPseudoKey(grid, "toto")).thenReturn(true);

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", null, "  ToTo ", ADDRESS))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void joinGrid_pseudoTakenAtTheSameMoment_isConflict() {
        // TBBUG-013: the check passes, but another player saved the same pseudo just before
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.save(any(Participation.class))).thenThrow(new DataIntegrityViolationException(
                "Unique index or primary key violation: \"PUBLIC.UK_PARTICIPATION_GRID_PSEUDO_KEY\""));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", null, "Toto", ADDRESS))
                .isInstanceOf(ConflictException.class)
                .satisfies(e -> assertThat(((ConflictException) e).getErrorCode()).isEqualTo(ErrorCode.PSEUDO_USED));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void joinGrid_otherDatabaseError_isNotHidden() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));
        when(participationRepository.save(any(Participation.class)))
                .thenThrow(new DataIntegrityViolationException("FK_PARTICIPATION_GRID"));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", null, "Toto", ADDRESS))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void toPseudoKey_isTrimmedLowerCase() {
        assertThat(Participation.toPseudoKey("  ToTo ")).isEqualTo("toto");
        assertThat(Participation.toPseudoKey(null)).isNull();
    }

    @Test
    void joinGrid_archivedGrid_isForbidden() {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        grid.setIsArchived(true);
        when(gridRepository.findByShareURL("share-uuid")).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> participationService.joinGrid("share-uuid", Requester.ofUser(user(2L)), "Bob", ADDRESS))
                .isInstanceOf(ForbiddenException.class);
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void canViewGrid_creatorAndApprovedParticipantsOnly() {
        User creator = user(1L);
        Grid grid = grid(creator, JoinMode.OPEN);
        Requester kicked = Requester.ofGuest("kicked");
        Requester stranger = Requester.ofGuest("stranger");
        Requester guest = Requester.ofGuest("guest");
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "guest"))
                .thenReturn(Optional.of(guestParticipation(4L, grid, "Toto", "guest")));
        Participation kickedParticipation = guestParticipation(5L, grid, "Titi", "kicked");
        kickedParticipation.setStatus(ParticipationStatus.KICKED);
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "kicked"))
                .thenReturn(Optional.of(kickedParticipation));
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "stranger")).thenReturn(Optional.empty());
        Requester pending = Requester.ofGuest("pending");
        Participation pendingParticipation = guestParticipation(6L, grid, "Tata", "pending");
        pendingParticipation.setStatus(ParticipationStatus.PENDING);
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "pending"))
                .thenReturn(Optional.of(pendingParticipation));

        assertThat(participationService.canViewGrid(grid, Requester.ofUser(creator))).isTrue();
        assertThat(participationService.canViewGrid(grid, guest)).isTrue();
        // TBBUG-008: a pending player cannot see the grid before the creator approves the request
        assertThat(participationService.canViewGrid(grid, pending)).isFalse();
        assertThat(participationService.canViewGrid(grid, kicked)).isFalse();
        assertThat(participationService.canViewGrid(grid, stranger)).isFalse();
        assertThat(participationService.canViewGrid(grid, null)).isFalse();
    }

    @Test
    void linkGuestParticipations_linksOnlyTheSamePseudo() {
        User newUser = user(7L);
        Grid grid1 = grid(user(1L), JoinMode.OPEN);
        Grid grid2 = grid(user(1L), JoinMode.OPEN);
        grid2.setId(11L);
        Participation sameP = guestParticipation(1L, grid1, "toto", "guest-token");
        Participation otherP = guestParticipation(2L, grid2, "Titi", "guest-token");
        when(participationRepository.findByGuestTokenHash(TokenHasher.hash("guest-token"))).thenReturn(List.of(sameP, otherP));
        when(participationRepository.findFirstByGridAndUseraccount(grid1, newUser)).thenReturn(Optional.empty());

        int linked = participationService.linkGuestParticipations(newUser, "guest-token", "Toto");

        assertThat(linked).isEqualTo(1);
        assertThat(sameP.getUser()).isSameAs(newUser);
        assertThat(sameP.getGuestTokenHash()).isNull();
        assertThat(otherP.getUser()).isNull();
        assertThat(otherP.getGuestTokenHash()).isEqualTo(TokenHasher.hash("guest-token"));
        verify(participationRepository).save(sameP);
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void linkGuestParticipations_skipsGridWhereUserAlreadyParticipates() {
        User newUser = user(7L);
        Grid grid = grid(user(1L), JoinMode.OPEN);
        Participation guestP = guestParticipation(1L, grid, "Toto", "guest-token");
        when(participationRepository.findByGuestTokenHash(TokenHasher.hash("guest-token"))).thenReturn(List.of(guestP));
        when(participationRepository.findFirstByGridAndUseraccount(grid, newUser))
                .thenReturn(Optional.of(participation(9L, grid, newUser, ParticipationStatus.APPROVED)));

        assertThat(participationService.linkGuestParticipations(newUser, "guest-token", "Toto")).isZero();
        assertThat(guestP.getUser()).isNull();
        verify(participationRepository, never()).save(any(Participation.class));
    }

    @Test
    void linkGuestParticipations_withoutGuestTokenOrPseudo_doesNothing() {
        assertThat(participationService.linkGuestParticipations(user(7L), null, "Toto")).isZero();
        assertThat(participationService.linkGuestParticipations(user(7L), "guest-token", " ")).isZero();
        verifyNoInteractions(participationRepository, gridSyncService);
    }

    @Test
    void getParticipants_approvedGuestSeesApprovedList() throws Exception {
        Grid grid = grid(user(1L), JoinMode.OPEN);
        Participation own = guestParticipation(4L, grid, "Toto", "guest");
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(participationRepository.findFirstByGridAndGuestTokenHash(grid, "guest")).thenReturn(Optional.of(own));
        when(participationRepository.findByGrid(grid)).thenReturn(List.of(own));

        Map<String, Object> result = participationService.getParticipants(10L, Requester.ofGuest("guest"));

        assertThat((List<?>) result.get("approved")).hasSize(1);
    }
}
