import { defineStore } from 'pinia';
import { computed, ref, watch } from 'vue';
import { twobingoApi } from '../services/api';
import { useUserStore } from './user';

// Cleanup of the old grids and accounts, for the admin (TB-16)
export const useAdminStore = defineStore('admin', () => {
    const userStore = useUserStore();

    // State
    // rules, grids and accounts to delete, and last run; null when unknown
    const status = ref(null);
    // result of the cleanup that the admin just ran
    const lastResult = ref(null);
    const loading = ref(false);
    const error = ref(null);

    // only for the display: the server checks the access
    const isAdmin = computed(() => userStore.currentUser?.admin === true);

    // changes when the data is cleared: the answers of older requests are ignored
    let session = 0;

    const clear = () => {
        session++;
        status.value = null;
        lastResult.value = null;
        loading.value = false;
        error.value = null;
    };

    // logout, or another user: the data of the admin must not stay in memory
    watch(isAdmin, (admin) => {
        if (!admin) clear();
    }, { flush: 'sync' });

    // run the requests with the loading and error states; one action at a time
    const execute = async (requests) => {
        if (loading.value) return;
        const current = session;
        loading.value = true;
        error.value = null;
        lastResult.value = null;
        try {
            await requests(() => current === session);
        } catch (err) {
            console.error('Error with the cleanup:', err);
            if (current === session) error.value = err.message;
        } finally {
            if (current === session) loading.value = false;
        }
    };

    // Actions
    const fetchCleanup = () => execute(async (isCurrent) => {
        const answer = await twobingoApi.getCleanupStatus();
        if (isCurrent()) status.value = answer;
    });

    const runCleanup = () => execute(async (isCurrent) => {
        const run = await twobingoApi.runCleanup();
        if (!isCurrent()) return;
        lastResult.value = run;
        // the lists are out of date now, also if the next request fails
        status.value = null;
        const answer = await twobingoApi.getCleanupStatus();
        if (isCurrent()) status.value = answer;
    });

    return {
        // State
        status,
        lastResult,
        loading,
        error,

        // Computed
        isAdmin,

        // Actions
        fetchCleanup,
        runCleanup,
        clear
    };
});
