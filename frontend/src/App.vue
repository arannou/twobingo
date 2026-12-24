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
        <div class="app-header inverted">
          <h1><RouterLink to="/">{{ t("app.title") }}</RouterLink></h1>
          <div>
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
  font-family: "Segoe UI", Tahoma, Geneva, Verdana, sans-serif;
  text-align: center;
  min-height: 100vh;
}

.app {
  display: flex;
  flex-direction: column;
  height: 100vh;
}

header {
  --focus: var(--text-on-dark);
  // white text needs a contrast of 4.5:1 on the whole gradient
  background: linear-gradient(135deg, #5468d6 0%, #764ba2 100%);
}

main {
  flex-grow: 2;
  border-radius: 20px;
  margin-top: -20px;
  background: var(--bg);
}

.app-header {
  padding: 20px;
  padding-bottom: 40px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: none;
  color: var(--text-on-dark);

  h1 {
    font-size: 32px;
    margin: 0;
    color: inherit;

    a {
      color: inherit;
      text-decoration: none;
    }
  }
}
nav {
  display: flex;
  gap: 20px;

  .nav-link {
    color: white;
    text-decoration: none;
    padding: 10px 20px;
    font-weight: 500;
    transition: background-color 0.3s;
    border-bottom: 2px solid transparent;

    &:hover {
      background-color: rgba(255, 255, 255, 0.1);
    }

    &.active {
      background-color: rgba(255, 255, 255, 0.2);
      border-bottom-color: white;
    }
  }
}

.locale-select {
  padding: 8px 10px;
  border: none;
  background: rgba(0, 0, 0, 0.15);
  color: white;
  min-width: 160px;

  option {
    background: var(--bg);
    color: var(--text);
  }

  ::picker(select) {
    border: none;
  }
}

.banner {
  padding: 15px;
  border-radius: 4px;
  margin-bottom: 20px;
}
.error-message {
  background-color: var(--red);
  color: var(--text-on-dark);
}

.loading-message {
  background-color: var(--yellow);
  color: var(--text-on-light);
}

.info-message {
  --focus: var(--text-on-light);
  background-color: var(--info);
  color: var(--text-on-light);
}

@media (max-width: variables.$breakPointMedium) {
  header {
    flex-direction: column;
    gap: 15px;
    align-items: flex-start;

    h1 {
      font-size: 24px;
    }

    nav {
      width: 100%;
      gap: 10px;
      display: flex;
    }

    .nav-link {
      flex: 1;
      text-align: center;
    }
  }
}
</style>
