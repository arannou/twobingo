// Anonymous players (TB-10): the browser keeps the guest token returned when joining a grid
// without an account, and the last pseudo used. The guest token gives access to these games
// until the player creates an account and links them.
const GUEST_TOKEN_KEY = 'twobingo:guestToken';
const GUEST_PSEUDO_KEY = 'twobingo:guestPseudo';
const CONNECTION_TOKEN_KEY = 'connectionToken';

export const guestSession = {
    getToken() {
        return localStorage.getItem(GUEST_TOKEN_KEY);
    },

    getPseudo() {
        return localStorage.getItem(GUEST_PSEUDO_KEY);
    },

    save(guestToken, pseudo) {
        if (guestToken) localStorage.setItem(GUEST_TOKEN_KEY, guestToken);
        if (pseudo) localStorage.setItem(GUEST_PSEUDO_KEY, pseudo);
    },

    clear() {
        localStorage.removeItem(GUEST_TOKEN_KEY);
        localStorage.removeItem(GUEST_PSEUDO_KEY);
    },
};

// forget a token that the server does not know any more (guest or account token, TB-24).
// Only the stored token that was sent is removed: a newer one is kept.
export function forgetToken(token) {
    if (!token) return;
    if (token === guestSession.getToken()) {
        guestSession.clear();
    }
    if (token === localStorage.getItem(CONNECTION_TOKEN_KEY)) {
        localStorage.removeItem(CONNECTION_TOKEN_KEY);
    }
}

// token sent to the backend: the account token first, else the guest token, else null
export function getAuthToken() {
    const connectionToken = localStorage.getItem(CONNECTION_TOKEN_KEY);
    if (connectionToken && connectionToken !== 'undefined') {
        return connectionToken;
    }
    return guestSession.getToken();
}
