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
        <span v-else class="profile-placeholder" aria-hidden="true">🙂</span>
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
            <!-- on a phone, the header has no room for the name -->
            <p class="menu-user-name">{{ store.currentUser.username || t('userThumbnail.guest') }}</p>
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

<style scoped lang="scss">
@use "../../variables";

.user-thumbnail,
.user-info {
  display: flex;
  align-items: center;
  gap: 0.6rem;
}

.user-name {
  max-width: 12rem;
  overflow: hidden;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-picture {
  display: block;
}

.profile-placeholder {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: var(--ball-1);
  font-size: 1.4rem;
  line-height: 1;
}

.user-dropdown {
  position: relative;
}

.dropdown-toggle {
  min-width: var(--touch);
  min-height: var(--touch);
}

.dropdown-menu {
  position: absolute;
  top: calc(100% + 0.6rem);
  right: 0;
  // above the cells and cards of the page
  z-index: 10;
  min-width: 12rem;
  padding: 0.4rem;
  border: 2px solid var(--border);
  border-radius: var(--radius-small);
  background: var(--paper);
  box-shadow: 0 6px 0 var(--paper-edge);
}

.menu-user-name {
  display: none;
  padding: 0.5rem 0.75rem;
  border-bottom: 2px dotted var(--border);
  color: var(--text-h);
  font-weight: 700;
  overflow-wrap: anywhere;
}

.dropdown-item {
  --focus: var(--text-h);
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: var(--touch);
  padding: 0.4rem 0.75rem;
  border-radius: 0.5rem;
  background: none;
  box-shadow: none;
  color: var(--text-h);
  font: 600 1rem/1.2 var(--title-font);
  text-decoration: none;
}

.dropdown-item:hover:not(:disabled) {
  background: var(--paper-soft);
  filter: none;
}

.dropdown-item:focus-visible {
  outline-offset: -3px;
}

@media (max-width: variables.$breakPointMedium) {
  .user-details {
    display: none;
  }

  .menu-user-name {
    display: block;
  }

  .profile-picture,
  .profile-placeholder {
    width: 36px;
    height: 36px;
  }
}
</style>
