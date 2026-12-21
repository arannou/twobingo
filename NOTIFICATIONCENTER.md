# NotificationCenter (Socket.io) Documentation

## Overview

The NotificationCenter sends real-time events from the backend to the browsers (TB-09). It uses Socket.io:
[netty-socketio](https://github.com/mrniko/netty-socketio) on the backend, `socket.io-client` v4 on the frontend.

Events are **not broadcast to everybody**. Each grid has a room `grid:{gridId}`. A browser joins the room of the
grid it displays, and the backend emits grid events to this room only.

The payloads are minimal (ids and flags only, never the share link nor a token). After `grid:updated`, clients
read the new state with the REST API.

## Backend

### Configuration

- Port **9092**, host `0.0.0.0`: `socketio.port` and `socketio.host` in `application.properties`.
- `SocketIOConfig` (`src/main/java/com/twobingo/config/SocketIOConfig.java`) creates and starts the server.
- Allowed origins (TB-19): the handshake is refused when its `Origin` header is not in
  `twobingo.cors.allowed-origins` (same list as the REST API, see
  [security.md](docs/technical/security.md#transport--configuration)). There is no `*` origin any more.

### Components

| Class | Role |
|-------|------|
| `config/GridSocketEventHandler` | Authenticates sockets when they connect; registers `grid:join` / `grid:leave` |
| `service/GridSyncService` | Room names, join/leave, emits `cell:changed`, `grid:updated`, `grid:deleted`, `grid:completed` (TB-21); removes a kicked or banned player's sockets from a room (`grid:kicked`, `grid:banned`) |
| `service/SocketService` | Holds the `SocketIOServer`; `notifyRoom(room, event, data)`, `getRoomClients(room)` |
| `service/AccessService` | Finds the user (or anonymous guest) of a token; shared with the REST security |

Emitting is best effort: an error while emitting is logged and never fails the REST request.

### Authentication

Sockets are authenticated with the same tokens as the REST API:
- the connection token of a registered user, or
- the guest token of an anonymous player (TB-10, see [participation.md](docs/technical/participation.md)).

The client sends the token in the Socket.io v4 `auth` payload: `{ token }`. The `AuthTokenListener` of the
default namespace checks it with `AccessService`:
- unknown or missing token: the connection is refused (`connect_error` with message `Unauthorized`);
- valid token: the `Requester` is stored on the socket (`client.set("requester", ...)`).

The token is not put in the URL, so it is not written in access logs.

### Events

| Direction | Event | Payload | Notes |
|-----------|-------|---------|-------|
| client → server | `grid:join` | `{ gridId }` | Accepted only if the socket user can view the grid: the creator, or an approved participant (not pending, kicked or banned, `ParticipationService.canViewGrid`). Otherwise ignored and logged. |
| client → server | `grid:leave` | `{ gridId }` | |
| server → room | `cell:changed` | `{ gridId, cellId, isChecked }` | A cell was checked or un-checked |
| server → room | `grid:updated` | `{ gridId }` | Grid saved, archived, join mode changed, participant joined / approved / rejected / kicked / banned / linked. Clients refetch via REST. |
| server → room | `grid:deleted` | `{ gridId }` | The creator deleted the grid. Clients leave the grid page. |
| server → room | `grid:completed` | `{ gridId }` | TB-21: a check made the grid complete (`size x size` checked cells). Sent once, after `cell:changed`. Clients refetch the grid and show the win banner. |
| server → client | `grid:kicked` | `{ gridId }` | TB-22: sent only to the sockets of the kicked player (same user id or same guest token), which then leave the room. The room also gets `grid:updated`. |
| server → client | `grid:banned` | `{ gridId }` | TB-22: same as `grid:kicked`, for a banned player. The frontend shows a specific message. |
| server → client | `connected` | welcome text | Sent on each connection |

### Emitting from a service

```java
// GridSyncService is injected in the services that change a grid
gridSyncService.notifyCellChanged(savedCell);
gridSyncService.notifyGridUpdated(gridId);
gridSyncService.notifyGridDeleted(gridId);
gridSyncService.notifyGridCompleted(gridId); // TB-21, from GridService.checkCell
// TB-22: send grid:kicked (or grid:banned) to the sockets of this player and remove them from the room
gridSyncService.removePlayerFromGrid(gridId, kickedRequester, GridSyncService.EVENT_GRID_KICKED);
```

### Removing a socket from a room (TB-22)

A socket keeps its room until it leaves or disconnects. When a player is kicked or banned,
`GridSyncService.removePlayerFromGrid` reads the sockets of the room (`SocketService.getRoomClients`), and for each
socket whose stored `Requester` is the same player (`Requester.isSamePlayer`: same user id, or same guest token),
sends `grid:kicked` or `grid:banned` and calls `leaveRoom`. All the tabs of this player are removed. A new
`grid:join` is refused, because the player cannot view the grid any more.

This event is sent at once, not after a commit like `emit`: `ParticipationService.kick` and `ban` are not
`@Transactional`, so the new status is already saved when the event is sent.

Known risk (low priority): a socket opened with a guest token keeps the guest identity after the guest's games are
linked to an account. A kick or ban of this player does not find this socket until it reconnects. See
[security.md](docs/technical/security.md#known-risks).

## Frontend

| File | Role |
|------|------|
| `src/services/notificationCenter.js` | Socket wrapper (singleton `useNotificationCenter()`): `connect`, `reconnect`, `on`, `off`, `emit` |
| `src/stores/notifications.js` | Pinia store used by components: `onEvent`, `offEvent`, `joinGridRoom`, `leaveGridRoom`, `reconnect` |
| `src/services/guestSession.js` | `getAuthToken()`: the account token, else the guest token |

- The socket sends `auth: (cb) => cb({ token: getAuthToken() })`: a function, so each (re)connection sends the
  current token.
- `App.vue` connects at startup and calls `reconnect()` when the user logs in or out; `JoinGrid.vue` calls it
  after an anonymous join. Without a token the connection is refused and the app works without real-time updates.
- Listeners registered with `on()` before the socket exists are attached when it is created.
- Automatic reconnection: 5 attempts, 1 to 5 seconds apart.

### Grid page (`GridPlayer.vue`)

1. On mount: listen to `cell:changed`, `grid:updated`, `grid:deleted`, `grid:kicked`, `grid:banned`, `grid:completed`, `connect`, then join the room of the grid.
2. `cell:changed`: `gridStore.applyCellChange(event)`. While a local toggle of the same cell is in flight, the event is
   kept, not applied. When the last request ends, the last kept event is applied if all our echoes are in (number of
   kept events >= number of successful requests); else the missing echoes come later and are applied in order (TBBUG-012).
3. `grid:updated`: `gridStore.refreshGrid(gridId)` (REST).
4. `grid:deleted`: remove the grid from the store, show a message on the dashboard, go to `/`.
   `grid:kicked` (TB-22): forget the selected grid (`gridStore.leaveKickedGrid`), show "You were removed from the
   grid ..." on the dashboard, go to `/`. `grid:banned`: the same, with "You were banned from the grid ...".
   `grid:completed` (TB-21): `gridStore.refreshGrid(gridId)`. The "Grid complete!" banner follows the cells
   (`isGridComplete`), so it is also shown after a reload, and hidden again if a cell is un-checked.
5. `connect` (first connection or reconnection): join the room again and refetch the grid.
6. On unmount: leave the room and remove the listeners.

`GridParticipants.vue` also reloads the participants list on `grid:updated` and on `connect`.

## Testing

- Backend: `GridSyncServiceTest`, `GridSocketEventHandlerTest`, and `TwobingoControllerTest` (room emissions on a
  mocked `SocketIOServer`).
- Frontend: `notificationCenter.spec.js`, `notifications.spec.js`, `GridPlayer.spec.js`.
- Manual check with two browsers: open the same grid, check a cell in one, it changes in the other.

Older documents `NOTIFICATIONCENTER_EXAMPLES.md` and `NOTIFICATIONCENTER_UPDATED.md` describe the first, global
broadcast design. They are kept for history only.
