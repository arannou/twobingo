package com.twobingo.service;

import com.corundumstudio.socketio.SocketIOClient;
import com.twobingo.model.Cell;
import com.twobingo.repository.GridRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Real-time grid synchronization (TB-09) on top of the Socket.io infrastructure.
 *
 * Clients emit {@code grid:join} / {@code grid:leave} with {@code { gridId }} to enter or leave
 * the room {@code grid:{gridId}}. Grid changes are emitted to that room only:
 * {@code cell:changed} with {@code { gridId, cellId, isChecked }} and {@code grid:updated} with
 * {@code { gridId }}, {@code grid:deleted} with {@code { gridId }}, {@code grid:completed} with {@code { gridId }}
 * when the last cell of the grid is checked (TB-21). Clients resync after a reconnection by re-joining and refetching via REST.
 * When a player is kicked or banned (TB-22), only their own sockets receive {@code grid:kicked} or
 * {@code grid:banned} with {@code { gridId }}, and these sockets leave the room.
 */
@Service
public class GridSyncService {

    public static final String EVENT_GRID_JOIN = "grid:join";
    public static final String EVENT_GRID_LEAVE = "grid:leave";
    public static final String EVENT_CELL_CHANGED = "cell:changed";
    public static final String EVENT_GRID_UPDATED = "grid:updated";
    public static final String EVENT_GRID_DELETED = "grid:deleted";
    public static final String EVENT_GRID_KICKED = "grid:kicked";
    public static final String EVENT_GRID_BANNED = "grid:banned";
    public static final String EVENT_GRID_COMPLETED = "grid:completed";

    /** Key of the {@link Requester} stored on each authenticated socket (see GridSocketEventHandler). */
    public static final String SOCKET_REQUESTER_KEY = "requester";

    private static final Logger logger = LoggerFactory.getLogger(GridSyncService.class);

    private final SocketService socketService;
    private final GridRepository gridRepository;

    public GridSyncService(SocketService socketService, GridRepository gridRepository) {
        this.socketService = socketService;
        this.gridRepository = gridRepository;
    }

    public static String roomName(Long gridId) {
        return "grid:" + gridId;
    }

    /**
     * Add the client to the grid room. Idempotent: joining twice keeps a single membership.
     * The caller must check first that the socket user can view the grid (see GridSocketEventHandler).
     *
     * @return true if the client joined the room
     */
    public boolean joinGrid(SocketIOClient client, Object payload) {
        Long gridId = extractGridId(payload);
        if (client == null || gridId == null || !gridRepository.existsById(gridId)) {
            logger.warn("Ignored {} with invalid payload: {}", EVENT_GRID_JOIN, payload);
            return false;
        }
        client.joinRoom(roomName(gridId));
        logger.debug("Socket {} joined room {}", client.getSessionId(), roomName(gridId));
        return true;
    }

    /**
     * Remove the client from the grid room.
     *
     * @return true if the payload was valid
     */
    public boolean leaveGrid(SocketIOClient client, Object payload) {
        Long gridId = extractGridId(payload);
        if (client == null || gridId == null) {
            logger.warn("Ignored {} with invalid payload: {}", EVENT_GRID_LEAVE, payload);
            return false;
        }
        client.leaveRoom(roomName(gridId));
        logger.debug("Socket {} left room {}", client.getSessionId(), roomName(gridId));
        return true;
    }

    /** Notify the grid room that a cell was checked or unchecked. */
    public void notifyCellChanged(Cell cell) {
        if (cell == null || cell.getGrid() == null || cell.getGrid().getId() == null) {
            return;
        }
        Long gridId = cell.getGrid().getId();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gridId", gridId);
        data.put("cellId", cell.getId());
        data.put("isChecked", cell.getIsChecked());
        emit(gridId, EVENT_CELL_CHANGED, data);
    }

    /** Notify the grid room that the grid or its participations changed; clients refetch via REST. */
    public void notifyGridUpdated(Long gridId) {
        if (gridId == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gridId", gridId);
        emit(gridId, EVENT_GRID_UPDATED, data);
    }

    /** Notify the grid room that the grid was deleted; clients leave the grid view. */
    public void notifyGridDeleted(Long gridId) {
        if (gridId == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gridId", gridId);
        emit(gridId, EVENT_GRID_DELETED, data);
    }

    /** Notify the grid room that all the cells of the grid are checked: the players won together (TB-21). */
    public void notifyGridCompleted(Long gridId) {
        if (gridId == null) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gridId", gridId);
        emit(gridId, EVENT_GRID_COMPLETED, data);
    }

    /**
     * A player was kicked or banned from the grid (TB-22): tell their sockets with the given event
     * ({@link #EVENT_GRID_KICKED} or {@link #EVENT_GRID_BANNED}), then remove these sockets from the grid room,
     * so that they receive no more events of this grid.
     * A socket is found by the requester stored on it (same user id, or same guest token).
     * The event is sent at once (not after the commit): the callers (kick, ban) are not transactional.
     *
     * @return the number of sockets removed from the room
     */
    public int removePlayerFromGrid(Long gridId, Requester player, String event) {
        if (gridId == null || player == null || event == null) {
            return 0;
        }
        String room = roomName(gridId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gridId", gridId);
        int removed = 0;
        // best effort, like emit: a socket problem must never fail the REST operation
        try {
            for (SocketIOClient client : socketService.getRoomClients(room)) {
                if (client.get(SOCKET_REQUESTER_KEY) instanceof Requester requester && requester.isSamePlayer(player)) {
                    client.sendEvent(event, data);
                    client.leaveRoom(room);
                    removed++;
                }
            }
        } catch (RuntimeException e) {
            logger.warn("Failed to remove the sockets of a player from grid {} ({})", gridId, event, e);
        }
        logger.info("{} socket(s) of a player removed from room {} ({})", removed, room, event);
        return removed;
    }

    private void emit(Long gridId, String event, Map<String, Object> data) {
        // inside a transaction, wait for the commit: clients refetch via REST and must see the new data,
        // and nothing is sent if the transaction is rolled back
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(gridId, event, data);
                }
            });
            return;
        }
        send(gridId, event, data);
    }

    private void send(Long gridId, String event, Map<String, Object> data) {
        // real-time notification is best effort: it must never fail the REST operation
        try {
            socketService.notifyRoom(roomName(gridId), event, data);
        } catch (RuntimeException e) {
            logger.warn("Failed to emit {} for grid {}", event, gridId, e);
        }
    }

    public static Long extractGridId(Object payload) {
        Object raw = payload instanceof Map<?, ?> map ? map.get("gridId") : null;
        if (raw instanceof Number number) {
            return number.longValue();
        }
        if (raw instanceof String text) {
            try {
                return Long.valueOf(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
