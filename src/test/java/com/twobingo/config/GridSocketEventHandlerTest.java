package com.twobingo.config;

import com.corundumstudio.socketio.AuthTokenListener;
import com.corundumstudio.socketio.AuthTokenResult;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIONamespace;
import com.corundumstudio.socketio.SocketIOServer;
import com.corundumstudio.socketio.listener.DataListener;
import com.twobingo.model.Grid;
import com.twobingo.model.User;
import com.twobingo.repository.GridRepository;
import com.twobingo.service.AccessService;
import com.twobingo.service.GridSyncService;
import com.twobingo.service.ParticipationService;
import com.twobingo.service.Requester;
import com.twobingo.service.SocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GridSocketEventHandlerTest {

    @Mock
    private SocketIOServer socketIOServer;

    @Mock
    private SocketIONamespace defaultNamespace;

    @Mock
    private GridSyncService gridSyncService;

    @Mock
    private AccessService accessService;

    @Mock
    private ParticipationService participationService;

    @Mock
    private GridRepository gridRepository;

    @Mock
    private SocketIOClient client;

    private SocketService socketService;
    private GridSocketEventHandler handler;

    @BeforeEach
    void setUp() {
        socketService = new SocketService();
        handler = new GridSocketEventHandler(socketIOServer, socketService, gridSyncService, accessService,
                participationService, gridRepository);
    }

    @Test
    @SuppressWarnings({ "rawtypes", "unchecked" })
    void registerListeners_bindsServerAuthenticationAndRoutesJoinAndLeave() throws Exception {
        when(socketIOServer.getNamespace("")).thenReturn(defaultNamespace);

        handler.registerListeners();

        assertThat(socketService.getSocketIOServer()).isSameAs(socketIOServer);
        verify(defaultNamespace).addAuthTokenListener(any(AuthTokenListener.class));
        ArgumentCaptor<DataListener> join = ArgumentCaptor.forClass(DataListener.class);
        ArgumentCaptor<DataListener> leave = ArgumentCaptor.forClass(DataListener.class);
        verify(socketIOServer).addEventListener(eq("grid:join"), eq(Map.class), join.capture());
        verify(socketIOServer).addEventListener(eq("grid:leave"), eq(Map.class), leave.capture());

        Map<String, Object> payload = Map.of("gridId", 7);
        leave.getValue().onData(client, payload, null);
        verify(gridSyncService).leaveGrid(client, payload);
    }

    @Test
    void authenticate_withValidToken_storesTheRequester() {
        Requester requester = Requester.ofGuest("guest-token");
        when(accessService.resolveToken("guest-token")).thenReturn(Optional.of(requester));

        AuthTokenResult result = handler.authenticate(Map.of("token", "guest-token"), client);

        assertThat(result.isSuccess()).isTrue();
        verify(client).set(GridSocketEventHandler.REQUESTER_KEY, requester);
    }

    @Test
    void authenticate_withMissingOrInvalidToken_isRefused() {
        when(accessService.resolveToken("bad")).thenReturn(Optional.empty());

        assertThat(handler.authenticate(Map.of("token", "bad"), client).isSuccess()).isFalse();
        assertThat(handler.authenticate(null, client).isSuccess()).isFalse();
        assertThat(handler.authenticate(Map.of("token", 42), client).isSuccess()).isFalse();
        verify(client, never()).set(eq(GridSocketEventHandler.REQUESTER_KEY), any());
    }

    @Test
    void joinGrid_allowedUser_joinsTheRoom() {
        Requester requester = Requester.ofUser(new User());
        Grid grid = new Grid();
        Map<String, Object> payload = Map.of("gridId", 7);
        when(client.get(GridSocketEventHandler.REQUESTER_KEY)).thenReturn(requester);
        when(gridRepository.findById(7L)).thenReturn(Optional.of(grid));
        when(participationService.canViewGrid(grid, requester)).thenReturn(true);
        when(gridSyncService.joinGrid(client, payload)).thenReturn(true);

        assertThat(handler.joinGrid(client, payload)).isTrue();
    }

    @Test
    void joinGrid_userWhoCannotViewTheGrid_isRefused() {
        Requester requester = Requester.ofGuest("stranger");
        Grid grid = new Grid();
        Map<String, Object> payload = Map.of("gridId", 7);
        when(client.get(GridSocketEventHandler.REQUESTER_KEY)).thenReturn(requester);
        when(gridRepository.findById(7L)).thenReturn(Optional.of(grid));
        when(participationService.canViewGrid(grid, requester)).thenReturn(false);

        assertThat(handler.joinGrid(client, payload)).isFalse();
        verify(gridSyncService, never()).joinGrid(any(), any());
    }

    @Test
    void joinGrid_unauthenticatedSocketOrUnknownGrid_isRefused() {
        Map<String, Object> payload = Map.of("gridId", 7);
        when(client.get(GridSocketEventHandler.REQUESTER_KEY)).thenReturn(null);
        assertThat(handler.joinGrid(client, payload)).isFalse();

        when(client.get(GridSocketEventHandler.REQUESTER_KEY)).thenReturn(Requester.ofGuest("guest"));
        when(gridRepository.findById(7L)).thenReturn(Optional.empty());
        assertThat(handler.joinGrid(client, payload)).isFalse();

        verify(gridSyncService, never()).joinGrid(any(), any());
    }
}
