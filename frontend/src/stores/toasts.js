import { defineStore } from 'pinia';
import { ref } from 'vue';

// how long a toast stays on screen, in milliseconds
export const TOAST_DURATION = 4000;

// Short popups that confirm a user action or report an error (TB-12).
// They are shown by the NotificationDisplay component, mounted once in App.vue.
export const useToastStore = defineStore('toast', () => {
    // { id, type: 'success' | 'error', message }
    const toasts = ref([]);
    const timers = new Map();
    let nextId = 1;

    const dismiss = (id) => {
        clearTimeout(timers.get(id));
        timers.delete(id);
        toasts.value = toasts.value.filter((toast) => toast.id !== id);
    };

    // show a toast; it is removed after `duration` ms (0 = stays until dismissed)
    const show = (type, message, duration = TOAST_DURATION) => {
        if (!message) return null;
        const id = nextId++;
        toasts.value = [...toasts.value, { id, type, message }];
        if (duration > 0) {
            timers.set(id, setTimeout(() => dismiss(id), duration));
        }
        return id;
    };

    const success = (message, duration) => show('success', message, duration);
    // the same error is on screen only once: the new toast replaces the old one (TBBUG-022)
    const error = (message, duration) => {
        const same = toasts.value.find((toast) => toast.type === 'error' && toast.message === message);
        if (same) dismiss(same.id);
        return show('error', message, duration);
    };

    const clear = () => {
        timers.forEach((timer) => clearTimeout(timer));
        timers.clear();
        toasts.value = [];
    };

    return { toasts, show, success, error, dismiss, clear };
});
