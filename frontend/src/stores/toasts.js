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
    const error = (message, duration) => show('error', message, duration);

    const clear = () => {
        timers.forEach((timer) => clearTimeout(timer));
        timers.clear();
        toasts.value = [];
    };

    return { toasts, show, success, error, dismiss, clear };
});
