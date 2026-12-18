package com.twobingo.config;

import com.corundumstudio.socketio.AuthTokenResult;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.corundumstudio.socketio.namespace.Namespace;
import com.twobingo.repository.GridRepository;
import com.twobingo.service.AccessService;
import com.twobingo.service.GridSyncService;
import com.twobingo.service.ParticipationService;
import com.twobingo.service.Requester;
import com.twobingo.service.SocketService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * Binds the Socket.io server to {@link SocketService} and registers the grid room events (TB-09).
 *
 * Sockets are authenticated when they connect: the client sends {@code auth: { token }}, with the
 * connection token of a registered user or the guest token of an anonymous player. A socket without
 * a valid token is refused. A socket can only join the room of a grid that its user can view.
 */
@Component
public class GridSocketEventHandler {

    /** Key of the {@link Requester} stored on each authenticated socket. */
    static final String REQUESTER_KEY = GridSyncService.SOCKET_REQUESTER_KEY;

    private static final Logger logger = LoggerFactory.getLogger(GridSocketEventHandler.class);

    private final SocketIOServer socketIOServer;
    private final SocketService socketService;
    private final GridSyncService gridSyncService;
    private final AccessService accessService;
    private final ParticipationService participationService;
    private final GridRepository gridRepository;

    public GridSocketEventHandler(SocketIOServer socketIOServer, SocketService socketService,
            GridSyncService gridSyncService, AccessService accessService,
            ParticipationService participationService, GridRepository gridRepository) {
        this.socketIOServer = socketIOServer;
        this.socketService = socketService;
        this.gridSyncService = gridSyncService;
        this.accessService = accessService;
        this.participationService = participationService;
        this.gridRepository = gridRepository;
    }

    @PostConstruct
    @SuppressWarnings("rawtypes")
    public void registerListeners() {
        socketService.setSocketIOServer(socketIOServer);
        socketIOServer.getNamespace(Namespace.DEFAULT_NAME).addAuthTokenListener(this::authenticate);
        socketIOServer.addEventListener(GridSyncService.EVENT_GRID_JOIN, Map.class,
                (client, data, ackRequest) -> joinGrid(client, data));
        socketIOServer.addEventListener(GridSyncService.EVENT_GRID_LEAVE, Map.class,
                (client, data, ackRequest) -> gridSyncService.leaveGrid(client, data));
    }

    /** Check the token sent by the client when it connects, and remember who the socket belongs to. */
    AuthTokenResult authenticate(Object authData, SocketIOClient client) {
        Object token = authData instanceof Map<?, ?> map ? map.get("token") : null;
        Optional<Requester> requester = token instanceof String text
                ? accessService.resolveToken(text)
                : Optional.empty();
        if (requester.isEmpty()) {
            logger.info("Socket {} refused: missing or invalid token", client.getSessionId());
            return new AuthTokenResult(false, Map.of("message", "Unauthorized"));
        }
        client.set(REQUESTER_KEY, requester.get());
        return AuthTokenResult.AuthTokenResultSuccess;
    }

    /** Join a grid room, only if the socket user can view this grid. */
    boolean joinGrid(SocketIOClient client, Object payload) {
        Object stored = client.get(REQUESTER_KEY);
        Long gridId = GridSyncService.extractGridId(payload);
        boolean allowed = stored instanceof Requester requester && gridId != null
                && gridRepository.findById(gridId)
                        .map(grid -> participationService.canViewGrid(grid, requester))
                        .orElse(false);
        if (!allowed) {
            logger.warn("Socket {} not allowed to join grid {}", client.getSessionId(), gridId);
            return false;
        }
        return gridSyncService.joinGrid(client, payload);
    }
}
