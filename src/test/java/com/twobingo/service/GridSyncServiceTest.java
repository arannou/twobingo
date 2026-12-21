package com.twobingo.service;

import com.corundumstudio.socketio.BroadcastOperations;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.twobingo.model.Cell;
import com.twobingo.model.Grid;
import com.twobingo.repository.GridRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GridSyncServiceTest {

    @Mock
    private SocketIOServer socketIOServer;

    @Mock
    private BroadcastOperations roomOperations;

    @Mock
    private SocketIOClient client;

    @Mock
    private GridRepository gridRepository;

    private GridSyncService gridSyncService;

    @BeforeEach
    void setUp() {
        SocketService socketService = new SocketService();
        socketService.setSocketIOServer(socketIOServer);
        gridSyncService = new GridSyncService(socketService, gridRepository);
    }

    private static Cell cell(long gridId, long cellId, Boolean checked) {
        Grid grid = new Grid();
        grid.setId(gridId);
        Cell cell = new Cell("content");
        cell.setId(cellId);
        cell.setGrid(grid);
        cell.setIsChecked(checked);
        return cell;
    }

    @Test
    void notifyCellChanged_emitsToGridRoomOnly() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);

        gridSyncService.notifyCellChanged(cell(7L, 3L, true));

        verify(roomOperations).sendEvent("cell:changed", Map.of("gridId", 7L, "cellId", 3L, "isChecked", true));
        verify(socketIOServer, never()).getBroadcastOperations();
    }

    @Test
    void notifyCellChanged_withUncheckedCell_sendsFalse() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);

        gridSyncService.notifyCellChanged(cell(7L, 3L, false));

        verify(roomOperations).sendEvent("cell:changed", Map.of("gridId", 7L, "cellId", 3L, "isChecked", false));
    }

    @Test
    void notifyCellChanged_withoutGrid_emitsNothing() {
        Cell orphan = new Cell("content");

        gridSyncService.notifyCellChanged(orphan);
        gridSyncService.notifyCellChanged(null);

        verifyNoInteractions(socketIOServer);
    }

    @Test
    void notifyGridUpdated_emitsMinimalPayloadToGridRoom() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);

        gridSyncService.notifyGridUpdated(7L);

        verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", 7L));
        verify(socketIOServer, never()).getBroadcastOperations();
    }

    @Test
    void notifyGridDeleted_emitsMinimalPayloadToGridRoom() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);

        gridSyncService.notifyGridDeleted(7L);
        gridSyncService.notifyGridDeleted(null);

        verify(roomOperations).sendEvent("grid:deleted", Map.of("gridId", 7L));
    }

    @Test
    void notifyGridCompleted_emitsMinimalPayloadToGridRoom() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);

        gridSyncService.notifyGridCompleted(7L);
        gridSyncService.notifyGridCompleted(null);

        verify(roomOperations).sendEvent("grid:completed", Map.of("gridId", 7L));
    }

    @Test
    void notifyGridUpdated_withNullId_emitsNothing() {
        gridSyncService.notifyGridUpdated(null);

        verifyNoInteractions(socketIOServer);
    }

    @Test
    void notify_withoutSocketServer_isNoop() {
        GridSyncService unbound = new GridSyncService(new SocketService(), gridRepository);

        assertThatCode(() -> unbound.notifyGridUpdated(7L)).doesNotThrowAnyException();
    }

    @Test
    void notify_socketFailure_doesNotPropagate() {
        when(socketIOServer.getRoomOperations(anyString())).thenReturn(roomOperations);
        doThrow(new IllegalStateException("socket down")).when(roomOperations).sendEvent(anyString(), any());

        assertThatCode(() -> gridSyncService.notifyGridUpdated(7L)).doesNotThrowAnyException();
    }

    @Test
    void joinGrid_existingGrid_joinsRoomAndIsIdempotent() {
        when(gridRepository.existsById(7L)).thenReturn(true);

        assertThat(gridSyncService.joinGrid(client, Map.of("gridId", 7))).isTrue();
        assertThat(gridSyncService.joinGrid(client, Map.of("gridId", "7"))).isTrue();

        // joinRoom is set-based in netty-socketio: re-joining after a reconnection is harmless
        verify(client, times(2)).joinRoom("grid:7");
    }

    @Test
    void joinGrid_unknownGrid_isIgnored() {
        when(gridRepository.existsById(99L)).thenReturn(false);

        assertThat(gridSyncService.joinGrid(client, Map.of("gridId", 99))).isFalse();
        verify(client, never()).joinRoom(anyString());
    }

    @Test
    void joinGrid_invalidPayload_isIgnored() {
        Map<String, Object> nullId = new HashMap<>();
        nullId.put("gridId", null);

        assertThat(gridSyncService.joinGrid(client, Map.of("gridId", "abc"))).isFalse();
        assertThat(gridSyncService.joinGrid(client, nullId)).isFalse();
        assertThat(gridSyncService.joinGrid(client, "7")).isFalse();
        assertThat(gridSyncService.joinGrid(client, null)).isFalse();

        verify(client, never()).joinRoom(anyString());
        verifyNoInteractions(gridRepository);
    }

    @Test
    void leaveGrid_leavesRoom() {
        assertThat(gridSyncService.leaveGrid(client, Map.of("gridId", 7L))).isTrue();

        verify(client).leaveRoom("grid:7");
    }

    @Test
    void leaveGrid_invalidPayload_isIgnored() {
        assertThat(gridSyncService.leaveGrid(client, Map.of())).isFalse();

        verify(client, never()).leaveRoom(anyString());
    }

    @Test
    void roomName_followsContract() {
        assertThat(GridSyncService.roomName(12L)).isEqualTo("grid:12");
    }

    @Test
    void notifyGridUpdated_insideTransaction_waitsForCommit() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);
        TransactionSynchronizationManager.initSynchronization();
        try {
            gridSyncService.notifyGridUpdated(7L);
            verifyNoInteractions(roomOperations);

            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
            verify(roomOperations).sendEvent("grid:updated", Map.of("gridId", 7L));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void notifyGridUpdated_insideRolledBackTransaction_sendsNothing() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            gridSyncService.notifyGridUpdated(7L);
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            verifyNoInteractions(socketIOServer);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // --- TB-22: kicked player ---

    private static com.twobingo.model.User user(long id) {
        com.twobingo.model.User user = new com.twobingo.model.User();
        user.setId(id);
        return user;
    }

    @Test
    void removePlayerFromGrid_kicksOnlyTheSocketsOfThisPlayer(@Mock SocketIOClient otherClient,
            @Mock SocketIOClient anonymousClient) {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);
        when(roomOperations.getClients()).thenReturn(List.of(client, otherClient, anonymousClient));
        // the socket keeps the user loaded when it connected: the ids are compared, not the objects
        when(client.get(GridSyncService.SOCKET_REQUESTER_KEY)).thenReturn(Requester.ofUser(user(2L)));
        when(otherClient.get(GridSyncService.SOCKET_REQUESTER_KEY)).thenReturn(Requester.ofUser(user(3L)));
        when(anonymousClient.get(GridSyncService.SOCKET_REQUESTER_KEY)).thenReturn(Requester.ofGuest("guest"));

        int removed = gridSyncService.removePlayerFromGrid(7L, Requester.ofUser(user(2L)), GridSyncService.EVENT_GRID_KICKED);

        assertThat(removed).isEqualTo(1);
        verify(client).sendEvent("grid:kicked", Map.of("gridId", 7L));
        verify(client).leaveRoom("grid:7");
        verify(otherClient, never()).leaveRoom(anyString());
        verify(otherClient, never()).sendEvent(anyString(), any());
        verify(anonymousClient, never()).leaveRoom(anyString());
    }

    @Test
    void removePlayerFromGrid_findsAnonymousPlayerByGuestToken() {
        when(socketIOServer.getRoomOperations("grid:7")).thenReturn(roomOperations);
        when(roomOperations.getClients()).thenReturn(List.of(client));
        when(client.get(GridSyncService.SOCKET_REQUESTER_KEY)).thenReturn(Requester.ofGuest("guest"));

        assertThat(gridSyncService.removePlayerFromGrid(7L, Requester.ofGuest("guest"), GridSyncService.EVENT_GRID_BANNED)).isEqualTo(1);
        // a banned player gets grid:banned instead of grid:kicked
        verify(client).sendEvent("grid:banned", Map.of("gridId", 7L));
        verify(client).leaveRoom("grid:7");
    }

    @Test
    void removePlayerFromGrid_neverFailsTheCaller() {
        when(socketIOServer.getRoomOperations("grid:7")).thenThrow(new IllegalStateException("socket down"));

        assertThatCode(() -> gridSyncService.removePlayerFromGrid(7L, Requester.ofGuest("guest"), GridSyncService.EVENT_GRID_BANNED))
                .doesNotThrowAnyException();
        assertThat(gridSyncService.removePlayerFromGrid(null, Requester.ofGuest("guest"), GridSyncService.EVENT_GRID_KICKED)).isZero();
        assertThat(gridSyncService.removePlayerFromGrid(7L, null, GridSyncService.EVENT_GRID_KICKED)).isZero();
    }

    @Test
    void removePlayerFromGrid_withoutServer_removesNothing() {
        GridSyncService withoutServer = new GridSyncService(new SocketService(), gridRepository);

        assertThat(withoutServer.removePlayerFromGrid(7L, Requester.ofGuest("guest"), GridSyncService.EVENT_GRID_BANNED)).isZero();
    }
}
