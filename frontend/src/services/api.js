
// API Service for Backend Communication
import { endLostSession, forgetToken, getAccountToken, getAuthToken } from './guestSession';
import { errorFromResponse, invalidTokenError, INVALID_TOKEN_CODE } from './apiError';
import { backendFetch } from './backend';

// error of a request sent with a token. When the server does not know this token any more (guest: request
// rejected, grid deleted, games linked to an account; account: session expired), forget it, so that the
// next request does not send it again (review P1-1, TB-24)
async function authErrorFromResponse(response, errorMessage, token) {
    const error = await errorFromResponse(response, errorMessage);
    if (error.code === INVALID_TOKEN_CODE) {
        forgetToken(token);
    }
    return error;
}

// token of an action that needs an account
function requireAccountToken() {
    if (endLostSession()) {
        throw invalidTokenError();
    }
    const token = getAccountToken();
    if (!token) {
        throw new Error('No authentication token found');
    }
    return token;
}

// authenticated request helper; returns parsed JSON, or true for empty responses
// the token is the account token, or the guest token of an anonymous player (TB-10)
async function authFetch(path, method, body, errorMessage, { tokenRequired = true } = {}) {
    // the action of a logged-in user must not be sent with the guest token (TBBUG-022)
    if (endLostSession() && tokenRequired) {
        throw invalidTokenError();
    }
    const token = getAuthToken();
    if (!token && tokenRequired) {
        throw new Error('No authentication token found');
    }
    const headers = token ? { 'Authorization': `Bearer ${token}` } : {};
    if (body !== undefined) {
        headers['Content-Type'] = 'application/json';
    }
    const response = await backendFetch(path, {
        method,
        headers,
        body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    if (!response.ok) {
        throw await authErrorFromResponse(response, errorMessage, token);
    }
    if (response.status === 204) {
        return true;
    }
    return response.json();
}

export const twobingoApi = {

    // heathcheck endpoint
    async healthCheck() {
        try {
            const response = await backendFetch('/health');
            if (response.ok) {
                console.info('API is online');
                sessionStorage.setItem("twobingo:online", true);
                return true;
            } else throw new Error('Health check failed');
        } catch (error) {
            sessionStorage.setItem("twobingo:online", false);
            console.error('API is offline:', error);
            return false;
        }

    },

    // user login
    async login(username, password) {
        const response = await backendFetch('/users/login', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ username, password }),
        });


        if (!response.ok) throw await errorFromResponse(response, 'Login failed');
        return response.json();
    },

    // user logout
    async logout(token) {
        const response = await backendFetch('/users/logout', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            },
        });
        if (!response.ok) throw new Error('Logout failed');
        return response.json();
    },


    // user registration; guestToken and pseudo link the games played anonymously (TB-10)
    async register(username, password, guestToken = null, pseudo = null) {
        const body = { username, password };
        if (guestToken && pseudo) {
            body.guestToken = guestToken;
            body.pseudo = pseudo;
        }
        const response = await backendFetch('/users/register', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body),
        });
        if (!response.ok) throw await errorFromResponse(response, 'Registration failed');
        return response.json();
    },

    // token validation
    async validateToken(token) {
        await this.healthCheck();
        // authenticate with token as auth header
        const response = await backendFetch('/validate-token', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            }
        });
        if (!response.ok) throw await authErrorFromResponse(response, 'Token validation failed', token);
        return response.json();
    },


    /* -------------- GRIDS --------------*/

    // grids of the user, or of the anonymous player of this browser
    async getGridsForUser(archived = false) {
        return authFetch(`/grids/user?archived=${archived ? 'true' : 'false'}`, 'GET', undefined,
            'Failed to fetch grids');
    },

    async getGridById(id) {
        return authFetch(`/grids/${id}`, 'GET', undefined, 'Failed to fetch grid');
    },

    async createGrid(gridData) {
        const token = requireAccountToken();
        const response = await backendFetch('/grids', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            },
            body: JSON.stringify(gridData),
        });
        if (!response.ok) throw await authErrorFromResponse(response, 'Failed to create grid', token);
        return response.json();
    },

    async updateGrid(id, gridData) {
        const token = requireAccountToken();
        const response = await backendFetch(`/grids/${id}`, {
            method: 'PUT',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            },
            body: JSON.stringify(gridData),
        });
        if (!response.ok) throw await authErrorFromResponse(response, 'Failed to update grid', token);
        return response.json();
    },

    // creator-only
    async deleteGrid(id) {
        return authFetch(`/grids/${id}`, 'DELETE', undefined, 'Failed to delete grid');
    },

    // approved participants, registered or anonymous
    async updateCell(cellId, { checked: isChecked }) {
        return authFetch(`/cells/${cellId}`, 'PUT', { checked: isChecked }, 'Failed to update cell');
    },

    // creator-only: archive / unarchive a grid
    async setGridArchived(id, archived) {
        return authFetch(`/grids/${id}/archive`, 'PUT', { archived }, 'Failed to update archive status');
    },

    // creator-only: change join mode (OPEN | APPROVAL)
    async setGridJoinMode(id, joinMode) {
        return authFetch(`/grids/${id}/join-mode`, 'PUT', { joinMode }, 'Failed to update join mode');
    },

    // join a grid from its invitation link; without any token, the player joins anonymously
    // and the response contains a guestToken (TB-10)
    async joinGrid(shareURL, pseudo) {
        const accountToken = getAccountToken();
        const participation = await authFetch(`/join/${encodeURIComponent(shareURL)}`, 'POST', { pseudo },
            'Failed to join grid', { tokenRequired: false });
        // the server did not know the account token and joined an anonymous player: the game needs the guest token
        if (participation.guestToken) {
            forgetToken(accountToken);
        }
        return participation;
    },

    // participants of a grid: { approved: [], pending: [] } (pending only for the creator)
    async getParticipations(gridId) {
        return authFetch(`/grids/${gridId}/participations`, 'GET', undefined, 'Failed to fetch participants');
    },

    // creator-only: approve a pending participation
    async approveParticipation(gridId, participationId) {
        return authFetch(`/grids/${gridId}/participations/${participationId}/approve`, 'PUT', undefined,
            'Failed to approve participant');
    },

    // creator-only: kick (remove) an approved participant, APPROVAL mode only (TB-22)
    async kickParticipation(gridId, participationId) {
        return authFetch(`/grids/${gridId}/participations/${participationId}/kick`, 'PUT', undefined,
            'Failed to remove participant');
    },

    // creator-only: ban a participant forever, in both join modes (TB-22)
    async banParticipation(gridId, participationId) {
        return authFetch(`/grids/${gridId}/participations/${participationId}/ban`, 'PUT', undefined,
            'Failed to ban participant');
    },

    // creator-only: reject a pending participation
    async rejectParticipation(gridId, participationId) {
        return authFetch(`/grids/${gridId}/participations/${participationId}`, 'DELETE', undefined,
            'Failed to reject participant');
    },


    /* -------------- ADMIN (TB-16) --------------*/

    // admin-only: cleanup rules, grids and accounts that a cleanup would delete now, and the last run
    async getCleanupStatus() {
        return authFetch('/admin/cleanup', 'GET', undefined, 'Failed to fetch the cleanup');
    },

    // admin-only: run the cleanup now; returns the run (date, number of deleted grids and accounts, failures)
    async runCleanup() {
        return authFetch('/admin/cleanup', 'POST', undefined, 'Failed to run the cleanup');
    }

};
