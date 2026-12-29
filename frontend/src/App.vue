<script setup>
import { useRoute } from "vue-router";
import { computed, nextTick, onMounted, onUnmounted, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useNotificationStore } from "./stores/notifications";
import { useServerStore } from "./stores/server";
import { useUserStore } from "./stores/user";

import UserThumbnail from "./components/UserComponents/UserThumbnail.vue";
import LoadingScreen from "./components/LoadingScreen.vue";
import NotificationDisplay from "./components/NotificationDisplay.vue";
import AppFooter from "./components/AppFooter.vue";

const notificationStore = useNotificationStore();
const serverStore = useServerStore();
const userStore = useUserStore();
const route = useRoute();
const { t, locale } = useI18n();

const languages = [
  { code: "en-US", label: "English (US)" },
  { code: "fr-FR", label: "Français" },
];

const storeLocale = () => {
  localStorage.setItem("locale", locale.value);
};

const loadLocale = () => {
  const loc = localStorage.getItem("locale");
  if (loc && languages.some((lang) => lang.code === loc)) {
    locale.value = loc;
  }
};

// the page language follows the displayed language
watch(
  locale,
  (code) => {
    document.documentElement.lang = code;
  },
  { immediate: true }
);

onMounted(loadLocale);

// ---- server that starts again after a pause (TB-26) ----
serverStore.startApp();

const isCovered = computed(() => serverStore.isSlow || serverStore.isUnavailable);

// the page behind the loading screen is inert, so it loses the focus: give it back after
let focusedElement = null;
watch(isCovered, async (covered) => {
  if (covered) {
    focusedElement = document.activeElement;
    return;
  }
  await nextTick();
  focusedElement?.focus?.();
  focusedElement = null;
});

// only the play page needs real-time events, and an open socket keeps the server running
watch(
  () => route.name === "GridPlayer" && !serverStore.isStarting,
  (isPlaying) => (isPlaying ? notificationStore.start() : notificationStore.stop()),
  { immediate: true }
);

// the socket is authenticated with the current token: connect again after login / logout
watch(
  () => userStore.currentUser.username,
  (username, previous) => {
    if (username !== previous) {
      notificationStore.reconnect();
    }
  }
);

onUnmounted(() => {
  notificationStore.stop();
});
</script>

<template>
  <div>
    <LoadingScreen v-if="isCovered" :failed="serverStore.isUnavailable" @retry="serverStore.retry()" />
    <!-- null removes the attribute: any value, even "false", makes the page inert -->
    <div class="app" :inert="isCovered || null">
      <header>
        <div class="app-header">
          <h1><RouterLink to="/">{{ t("app.title") }}</RouterLink></h1>
          <div class="header-tools">
            <select
              v-model="locale"
              class="locale-select"
              name="language-select"
              :aria-label="t('app.language')"
              @change="storeLocale"
            >
              <option
                v-for="lang in languages"
                :key="lang.code"
                :value="lang.code"
              >
                {{ lang.label }}
              </option>
            </select>
            <UserThumbnail v-if="!serverStore.isStarting" />
          </div>
        </div>
        <!-- <nav>
          <router-link to="/" class="nav-link" :class="{ active: route.path === '/' }">
            titre 1
          </router-link>
          <router-link to="/grid-editor" class="nav-link" :class="{ active: route.path === '/grid-editor' }">
            titre 2
          </router-link>
        </nav> -->
      </header>
      <main>
        <router-view v-if="!serverStore.isStarting" />
      </main>
      <AppFooter />
      <NotificationDisplay />
    </div>
  </div>
</template>

<style lang="scss">
@use "variables";

* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  text-align: center;
  min-height: 100vh;
}

.app {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

main {
  flex-grow: 1;
  width: 100%;
  max-width: 72rem;
  margin: 0 auto;
  padding: 0.5rem 1.25rem 1.5rem;
}

.app-header {
  --focus: var(--page-text);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  max-width: 72rem;
  margin: 0 auto;
  padding: 0.75rem 1.25rem;
  color: var(--page-text);

  h1 {
    font-size: 2rem;
    color: inherit;

    a {
      display: flex;
      align-items: center;
      min-height: var(--touch);
      color: inherit;
      font-weight: inherit;
      text-decoration: none;
      // the name stays in one piece
      overflow-wrap: normal;

      // two bingo balls, for the "two" of the name
      &::before {
        content: "";
        width: 0.7em;
        height: 0.7em;
        margin-right: 0.55em;
        border-radius: 50%;
        background: var(--ball-2);
        box-shadow: 0.3em 0.2em 0 var(--ball-1);
      }
    }
  }
}

.header-tools {
  display: flex;
  align-items: center;
  gap: 1rem;
}

nav {
  display: flex;
  gap: 1.25rem;
}

.locale-select {
  width: 8.5rem;
  border-color: rgb(255 255 255 / 60%);
  background-color: rgb(0 0 0 / 25%);
  color: var(--page-text);

  option {
    background: var(--paper);
    color: var(--text-h);
  }
}

.banner {
  --focus: var(--text-on-light);
  margin-bottom: 1rem;
  padding: 0.75rem 1rem;
  border-radius: var(--radius-small);
  color: var(--text-on-light);
  font-weight: 700;
  overflow-wrap: anywhere;
}

.error-message {
  --focus: var(--text-on-dark);
  background-color: var(--failure);
  color: var(--text-on-dark);
}

.loading-message {
  background-color: var(--warning);
}

.info-message {
  background-color: var(--info);

  button {
    margin-top: 0.5rem;
  }
}

@media (max-width: variables.$breakPointMedium) {
  main {
    padding: 0.25rem 0.5rem 1.25rem;
  }

  // one compact row: the grid needs the height
  .app-header {
    padding: 0.4rem 0.75rem;

    h1 {
      font-size: 1.4rem;
    }
  }

  .header-tools {
    gap: 0.5rem;
  }

  .locale-select {
    width: 6.6rem;
    padding: 0.25rem 0.5rem;
  }
}

// the smallest screens: no decoration in the header
@media (max-width: variables.$breakPointSmall) {
  .app-header h1 a::before {
    display: none;
  }

  .locale-select {
    width: 6rem;
  }
}
</style>
