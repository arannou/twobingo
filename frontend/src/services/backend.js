import { ref } from 'vue';
import { translateError } from './apiError';

// The backend can be stopped when nobody uses it (TB-26): it needs up to 30 seconds to start again.
// Every request goes through backendFetch, which shows a loading screen when the backend may be
// stopped. A slow request during a game does not cover the page.

// address of the backend, set when the site is built, without a final "/".
// Empty = same address as the site (Docker, local development).
export const BACKEND_URL = (import.meta.env.VITE_BACKEND_URL ?? '').replace(/\/+$/, '');
const API_BASE_URL = `${BACKEND_URL}/api/twobingo`;

// a longer wait shows the loading screen, in milliseconds: no flash when the backend is already running
export const SLOW_AFTER = 1000;
// without an answer for this time, the backend may be stopped: check it before the next request
export const IDLE_AFTER = 5 * 60 * 1000;
export const RETRY_DELAY = 2000;
// a single check, and all the checks together
const CHECK_TIMEOUT = 45 * 1000;
export const GIVE_UP_AFTER = 90 * 1000;

// true until the first answer of the backend: the pages are not displayed yet
export const isStarting = ref(false);
// the backend did not start in time
export const isUnavailable = ref(false);
// the wait is long enough to show the loading screen
export const isSlow = ref(false);

let lastAnswerAt = null;
let currentWait = null;

const wait = (delay) => new Promise((resolve) => setTimeout(resolve, delay));

async function isUp() {
    try {
        const response = await fetch(`${API_BASE_URL}/health`, { signal: AbortSignal.timeout(CHECK_TIMEOUT) });
        return response.ok;
    } catch {
        return false;
    }
}

async function checkUntilUp() {
    const giveUpAt = Date.now() + GIVE_UP_AFTER;
    while (!(await isUp())) {
        if (Date.now() >= giveUpAt) {
            isUnavailable.value = true;
            return false;
        }
        await wait(RETRY_DELAY);
    }
    lastAnswerAt = Date.now();
    return true;
}

// wait until the backend answers; false if it does not start in time. One check at a time.
export function waitForBackend() {
    if (!currentWait) {
        isUnavailable.value = false;
        const timer = setTimeout(() => {
            isSlow.value = true;
        }, SLOW_AFTER);
        currentWait = checkUntilUp().finally(() => {
            clearTimeout(timer);
            isSlow.value = false;
            currentWait = null;
        });
    }
    return currentWait;
}

// first load of the site: the pages wait for the backend
export async function startApp() {
    isStarting.value = true;
    if (await waitForBackend()) {
        isStarting.value = false;
    }
}

// fetch a path of the API. After a pause, a check wakes the backend up first: the request itself is sent only once,
// because a creation must not be repeated.
export async function backendFetch(path, options) {
    if (lastAnswerAt !== null && Date.now() - lastAnswerAt > IDLE_AFTER && !(await waitForBackend())) {
        const error = new Error(translateError('server-unavailable'));
        error.code = 'server-unavailable';
        throw error;
    }
    const response = await fetch(`${API_BASE_URL}${path}`, options);
    lastAnswerAt = Date.now();
    return response;
}
