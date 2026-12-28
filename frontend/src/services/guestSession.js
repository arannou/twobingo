import { invalidTokenError } from './apiError';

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

// { isLoggedIn(), onEnd(message) }: set by the user store, because a service does not import a store (TBBUG-022)
let accountListener = null;

export function setAccountListener(listener) {
    accountListener = listener;
}

// account token of this browser, or null
export function getAccountToken() {
    const token = localStorage.getItem(CONNECTION_TOKEN_KEY);
    return token && token !== 'undefined' ? token : null;
}

// forget a token that the server does not know any more (guest or account token, TB-24).
// Only the stored token that was sent is removed: a newer one is kept.
export function forgetToken(token) {
    if (!token) return;
    if (token === guestSession.getToken()) {
        guestSession.clear();
    }
    if (token === localStorage.getItem(CONNECTION_TOKEN_KEY)) {
        localStorage.removeItem(CONNECTION_TOKEN_KEY);
        accountListener?.onEnd(invalidTokenError().message);
    }
}

// true when the page shows a user but the account token is gone (e.g. logout in another tab):
// the session of the page is ended too
export function endLostSession() {
    if (getAccountToken() || !accountListener?.isLoggedIn()) return false;
    accountListener.onEnd(invalidTokenError().message);
    return true;
}

// token sent to the backend: the account token first, else the guest token, else null
export function getAuthToken() {
    return getAccountToken() ?? guestSession.getToken();
}
