import { io } from 'socket.io-client';
import { ref } from 'vue';
import { getAuthToken } from './guestSession';

export class NotificationCenter {
  // '/' = same address as the site: nginx (or Vite in development) forwards /socket.io to the Socket.io server
  constructor(url = '/') {
    this.socket = null;
    this.url = url;
    this.isConnected = ref(false);
    this.userId = null;
    this.listeners = new Map();
  }

  /**
   * Initialize and connect to the Socket.io server.
   * Nothing happens without a token (no login, no joined grid): the server would refuse the socket.
   * reconnect() opens it later.
   */
  connect() {
    if (this.socket || !getAuthToken()) {
      return Promise.resolve();
    }

    return new Promise((resolve, reject) => {
      try {
        this.socket = io(this.url, {
          // the server refuses sockets without a valid token (account or guest token).
          // A function, so that each (re)connection sends the current token.
          auth: (callback) => callback({ token: getAuthToken() }),
          reconnection: true,
          reconnectionDelay: 1000,
          reconnectionDelayMax: 5000,
          reconnectionAttempts: 5,
        });

        // attach the listeners registered before the socket existed
        this.listeners.forEach((callbacks, event) => {
          callbacks.forEach((callback) => this.socket.on(event, callback));
        });

        this.socket.on('connect', () => {
          console.log('NotificationCenter connected:', this.socket.id);
          this.isConnected.value = true;
          resolve();
        });

        this.socket.on('disconnect', () => {
          console.log('NotificationCenter disconnected');
          this.isConnected.value = false;
        });

        this.socket.on('connected', (message) => {
          console.log('Server message:', message);
        });

        this.socket.on('registered', (userId) => {
          console.log('User registered:', userId);
          this.userId = userId;
        });

        this.socket.on('error', (error) => {
          console.error('Socket.io error:', error);
          reject(error);
        });

        // e.g. expired token: the app works without real-time updates until reconnect()
        this.socket.on('connect_error', (error) => {
          console.warn('NotificationCenter connection refused:', error?.message);
          this.isConnected.value = false;
          resolve();
        });
      } catch (error) {
        console.error('Failed to connect:', error);
        reject(error);
      }
    });
  }


  /**
   * Listen to a notification event
   */
  on(event, callback) {
    // listeners are kept even before connect(), and attached when the socket is created
    if (!this.listeners.has(event)) {
      this.listeners.set(event, []);
    }
    this.listeners.get(event).push(callback);
    if (this.socket) {
      this.socket.on(event, callback);
    }
  }

  /**
   * Listen to an event only once
   */
  once(event, callback) {
    if (this.socket) {
      this.socket.once(event, callback);
    }
  }

  /**
   * Remove listener from an event
   */
  off(event, callback) {
    if (this.socket) {
      this.socket.off(event, callback);
    }
    if (this.listeners.has(event)) {
      const callbacks = this.listeners.get(event);
      const index = callbacks.indexOf(callback);
      if (index > -1) {
        callbacks.splice(index, 1);
      }
    }
  }

  /**
   * Emit an event to the server
   */
  emit(event, data) {
    if (this.socket) {
      this.socket.emit(event, data);
    }
  }


  /**
   * Connect again, with the current token. Called when the user logs in or out,
   * or joins a grid as an anonymous player. Without a token (logout), the socket stays closed.
   */
  reconnect() {
    if (!this.socket) {
      return this.connect();
    }
    this.socket.disconnect();
    if (getAuthToken()) {
      this.socket.connect();
    }
    return Promise.resolve();
  }

  /**
   * Disconnect from the server
   */
  disconnect() {
    if (this.socket) {
      this.socket.disconnect();
      this.isConnected.value = false;
    }
  }

  /**
   * Get connection status
   */
  getConnectionStatus() {
    return this.isConnected;
  }

  /**
   * Check if connected
   */
  isSocketConnected() {
    return this.isConnected.value;
  }

  /**
   * Get current user ID
   */
  getCurrentUserId() {
    return this.userId;
  }
}

// Create a singleton instance
let instance = null;

export function useNotificationCenter(url = '/') {
  if (!instance) {
    instance = new NotificationCenter(url);
  }
  return instance;
}
