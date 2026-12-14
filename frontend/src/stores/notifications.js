import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { useNotificationCenter } from '../services/notificationCenter.js';

export const useNotificationStore = defineStore('notification', () => {
    const connectionStatus = ref(false);
    const notificationCenter = useNotificationCenter();

    /**
     * Initialize notification center
     */
    const initializeNotificationCenter = async (userId) => {
        try {
            await notificationCenter.connect();
            connectionStatus.value = notificationCenter.isSocketConnected();

            // Listen to connection status changes
            notificationCenter.on('connect', () => {
                connectionStatus.value = true;
            });

            notificationCenter.on('disconnect', () => {
                connectionStatus.value = false;
            });

        } catch (error) {
            console.error('Failed to initialize notification center:', error);
        }
    };


    /**
     * Listen to a custom event
     */
    const onEvent = (event, callback) => {
        notificationCenter.on(event, callback);
    };


    /**
     * Stop listening to a custom event
     */
    const offEvent = (event, callback) => {
        notificationCenter.off(event, callback);
    };

    /**
     * Emit a custom event to the server
     */
    const emitEvent = (event, data) => {
        notificationCenter.emit(event, data);
    };

    /**
     * Join the real-time room of a grid (server room `grid:{gridId}`).
     * When the socket is not connected yet, the 'connect' listener of the caller must join again.
     */
    const joinGridRoom = (gridId) => {
        if (gridId == null || !notificationCenter.isSocketConnected()) return false;
        notificationCenter.emit('grid:join', { gridId });
        return true;
    };

    /**
     * Leave the real-time room of a grid
     */
    const leaveGridRoom = (gridId) => {
        if (gridId == null || !notificationCenter.isSocketConnected()) return false;
        notificationCenter.emit('grid:leave', { gridId });
        return true;
    };

    /**
     * Connect again with the current token (login, logout, anonymous join)
     */
    const reconnect = async () => {
        try {
            await notificationCenter.reconnect();
        } catch (error) {
            console.error('Failed to reconnect notification center:', error);
        }
    };

    /**
     * Disconnect notification center
     */
    const disconnect = () => {
        notificationCenter.disconnect();
        connectionStatus.value = false;
    };

    return {
        connectionStatus,
        initializeNotificationCenter,
        onEvent,
        offEvent,
        emitEvent,
        joinGridRoom,
        leaveGridRoom,
        reconnect,
        disconnect,
    };
});
