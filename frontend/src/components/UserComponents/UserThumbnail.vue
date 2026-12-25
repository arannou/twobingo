<script setup>
import { useRouter } from 'vue-router'
import { computed, onMounted, ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const store = useUserStore()
const { t } = useI18n()
const isDropdownOpen = ref(false)
const toggleButton = useTemplateRef('toggleButton')

// URLs of the bundled avatars; an unknown avatar shows the placeholder
const avatars = import.meta.glob('../../assets/avatars/*.svg', { eager: true, query: '?url', import: 'default' })
const avatarUrl = computed(() => avatars[`../../assets/avatars/${store.currentUser.avatarImagePath}`])

const toggleDropdown = () => {
  isDropdownOpen.value = !isDropdownOpen.value
}

const logout = () => {
    store.logout().then(() => {
      router.push('/')
    })
}

// the focused entry gets hidden: move the focus back to the toggle
const closeAndFocusToggle = () => {
    if (!isDropdownOpen.value) return
    isDropdownOpen.value = false
    toggleButton.value.focus()
}

const closeDropdown = (evt) => {
    if (!evt.currentTarget.contains(evt.relatedTarget)) {
        isDropdownOpen.value = false;
    }
}

onMounted(() => {
    store.getLoggedUser()
})
</script>

<template>
  <div class="user-thumbnail">
    <div class="user-info">
        <img
            v-if="avatarUrl"
            :src="avatarUrl"
            width="40px"
            height="40px"
            :alt="t('userThumbnail.altProfilePicture')"
            class="profile-picture"
        />
        <span v-else class="profile-placeholder" aria-hidden="true">⚫</span>
        <div class="user-details">
            <p class="user-name" v-if="store.currentUser.username">{{ store.currentUser.username }}</p>
            <p class="user-name" v-else>{{ t('userThumbnail.guest') }}</p>
        </div>
    </div>
    <!-- dropdown -->
    <div class="user-dropdown" @focusout="evt => closeDropdown(evt)" @keydown.esc="closeAndFocusToggle()">
        <button ref="toggleButton" type="button" class="dropdown-toggle small" :aria-label="t('userThumbnail.menu')"
            :aria-expanded="isDropdownOpen" aria-controls="user-menu" @click="toggleDropdown"><span aria-hidden="true">{{isDropdownOpen ? '▲' : '▼'}}</span></button>
        <div id="user-menu" class="dropdown-menu" v-show="isDropdownOpen" @click="closeAndFocusToggle()">
            <template v-if="!store.currentUser.username">
                <RouterLink to="/login" class="dropdown-item">{{ t('userThumbnail.login') }}</RouterLink>
                <RouterLink to="/register" class="dropdown-item">{{ t('userThumbnail.register') }}</RouterLink>
            </template>
            <template v-else>
                <!-- these pages do not exist yet -->
                <button type="button" class="dropdown-item" disabled>{{ t('userThumbnail.profile') }}</button>
                <button type="button" class="dropdown-item" disabled>{{ t('userThumbnail.settings') }}</button>
                <RouterLink v-if="store.currentUser.admin" to="/admin/cleanup" class="dropdown-item">{{ t('userThumbnail.cleanup') }}</RouterLink>
                <button type="button" class="dropdown-item" @click="logout()">{{ t('userThumbnail.logout') }}</button>
            </template>
        </div>
    </div>
  </div>
</template>

<style scoped>
.user-dropdown {
  position: relative;
}

.dropdown-menu {
  position: absolute;
  top: 100%;
  right: 0;
  border-radius: 4px;
  min-width: 150px;
  /* above the cells and cards of the page */
  z-index: 10;
}

.dropdown-item {
  --focus: var(--text-h);
  display: block;
  width: 100%;
  padding: 8px 12px;
  border-radius: 0;
  font: inherit;
  letter-spacing: inherit;
  text-decoration: none;
  color: var(--text);
  background: var(--bg-highlight);
}

.dropdown-item:hover:not(:disabled) {
  filter: brightness(105%);
  font-weight: bold;
}

.dropdown-item:focus-visible {
  outline-offset: -3px;
}

.dropdown-item:disabled {
  filter: none;
  color: color-mix(in srgb, var(--text) 60%, var(--bg-highlight));
}

.user-info {
  display: flex;
  align-items: center;
  gap: 1rem;
}
.user-thumbnail {
  padding-top: 1rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
</style>