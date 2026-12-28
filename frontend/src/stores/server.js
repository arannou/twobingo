import { defineStore } from 'pinia';
import { isSlow, isStarting, isUnavailable, startApp, waitForBackend } from '../services/backend';

// State of the backend, which can be stopped when nobody uses it (TB-26). See services/backend.js.
export const useServerStore = defineStore('server', () => {
    // "try again" after a failure: also displays the pages if they were waiting
    const retry = () => (isStarting.value ? startApp() : waitForBackend());

    return { isStarting, isSlow, isUnavailable, startApp, retry };
});
