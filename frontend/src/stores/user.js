import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { useToastStore } from './toasts';
import { twobingoApi } from '../services/api';
import { guestSession, setAccountListener } from '../services/guestSession';
import { INVALID_TOKEN_CODE } from '../services/apiError';

export const useUserStore = defineStore('user', () => {
    // State
    const currentUser = ref({});
    const loading = ref(false);
    const error = ref(null);

    // the account token was refused, or removed in another tab (TBBUG-022)
    const toastStore = useToastStore();
    setAccountListener({
        isLoggedIn: () => !!currentUser.value.username,
        onEnd: (message) => {
            currentUser.value = {};
            toastStore.error(message);
        },
    });

    // Actions
    const getLoggedUser = async () => {
        loading.value = true;
        error.value = null;

        try {
            const token = localStorage.getItem('connectionToken');
            if (!token) {
                return null;
            }
            if (token == 'undefined') {
                localStorage.removeItem('connectionToken');
                return null;
            }
            const response = await twobingoApi.validateToken(token);
            currentUser.value = response;
            return response;
        } catch (err) {
            error.value = err.message;
            console.error('Error getting connection', err);
            // session expired: the API service forgot the token, unless a newer one was stored meanwhile
            if (err.code === INVALID_TOKEN_CODE && !localStorage.getItem('connectionToken')) {
                currentUser.value = {};
            }
        } finally {
            loading.value = false;
        }
    };

    // register user. With linkPseudo, the games played anonymously in this browser
    // with this pseudo are linked to the new account (TB-10).
    const register = async (username, password, repeatedPassword, linkPseudo = null) => {
        if (!username || !password || !repeatedPassword) {
            error.value = 'All fields are required';
            return;
        }
        loading.value = true;
        error.value = null;

        // ensure passwords match
        if (password !== repeatedPassword) {
            error.value = 'Passwords do not match';
            loading.value = false;
            return;
        }

        // encrypt password
        const encryptedPassword = btoa(password);

        // api call
        try {
            const guestToken = guestSession.getToken();
            const pseudo = linkPseudo ? linkPseudo.trim() : '';
            const user = guestToken && pseudo
                ? await twobingoApi.register(username, encryptedPassword, guestToken, pseudo)
                : await twobingoApi.register(username, encryptedPassword);
            currentUser.value = user;
            localStorage.setItem('connectionToken', user.connectionToken);
        } catch (err) {
            error.value = err.message;
            console.error('Error registering user', err);
        } finally {
            loading.value = false;
        }
    };

    // login user
    const login = async (username, password) => {
        if (!username || !password) {
            error.value = 'Username and password are required';
            return;
        }
        loading.value = true;
        error.value = null;

        // encrypt password
        const encryptedPassword = btoa(password);
        try {
            const user = await twobingoApi.login(
                username,
                encryptedPassword
            );
            currentUser.value = user;
            localStorage.setItem('connectionToken', user.connectionToken);
            return user;
        } catch (err) {
            console.error('Error logging in user:', err);
            error.value = err.message;
        } finally {
            loading.value = false;
        }
    };

    // logout user
    const logout = async () => {
        loading.value = true;
        error.value = null;

        try {
            const token = localStorage.getItem('connectionToken');
            // before the request: a request refused meanwhile must not say that the session expired (TBBUG-022)
            currentUser.value = {};
            localStorage.removeItem('connectionToken');
            if (!token) {
                return false;
            }
            await twobingoApi.logout(token);

        } catch (err) {
            error.value = err.message;
        } finally {
            loading.value = false;
        }

    };

    return {
        // State
        currentUser,
        loading,
        error,

        // Computed


        // Actions
        getLoggedUser,
        register,
        login,
        logout

    };
});
