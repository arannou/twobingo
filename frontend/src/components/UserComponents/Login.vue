<script setup>
import { useRouter, useRoute } from 'vue-router'
import { ref, onMounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '../../stores/user'
import { guestSession } from '../../services/guestSession'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const { t } = useI18n()

const isloggedIn = ref(false)

const username = ref('')
const password = ref('')
const repeatedPassword = ref('')

// TB-10: an anonymous player of this browser can link their games to the new account
const hasGuestGames = !!guestSession.getToken()
const linkGames = ref(hasGuestGames)
const linkPseudo = ref(guestSession.getPseudo() || '')

// props
const props = defineProps({
    mode: {
        type: String,
        default: 'login'
    }
})


const login = () => userStore.login(username.value, password.value)

const register = () => {
    const pseudo = hasGuestGames && linkGames.value ? linkPseudo.value : null
    return userStore.register(username.value, password.value, repeatedPassword.value, pseudo)
}

// Enter can be pressed again while the request runs: send the form only once
const submitting = ref(false)

const submit = async () => {
    if (submitting.value) return
    submitting.value = true
    try {
        await (props.mode === 'login' ? login() : register())
        if (!userStore.error) {
            router.push('/')
        }
    } finally {
        submitting.value = false
    }
}

onMounted(() => {
    userStore.error = null; // Clear any previous errors
    userStore.getLoggedUser().then((user) => {
        if (user) {
            isloggedIn.value = true;
            router.push('/'); // Redirect to home page if already logged in

        }
    });
    
})
</script>

<template>
  <div class="login-view">
    <form class="form" @submit.prevent="submit()">
        <template v-if="mode === 'login'">
            <RouterLink to="/register">{{ t('login.noAccount') }}</RouterLink>
            <div class="field">
                <label for="login-username">{{ t('login.username') }}</label>
                <input id="login-username" v-model="username" name="username" type="text" autocomplete="username" />
            </div>
            <div class="field">
                <label for="login-password">{{ t('login.password') }}</label>
                <input id="login-password" v-model="password" name="password" type="password" autocomplete="current-password" />
            </div>
            <div class="button-group">
                <button type="submit" class="primary">{{ t('login.login') }}</button>
                <button type="button" @click="router.push('/')">{{ t('login.cancel') }}</button>
            </div>
        </template>
        <template v-else>
            <RouterLink to="/login">{{ t('login.haveAccount') }}</RouterLink>
            <div class="field">
                <label for="register-username">{{ t('login.username') }}</label>
                <input id="register-username" v-model="username" name="username" type="text" maxlength="255" autocomplete="username" />
            </div>
            <div class="field">
                <label for="register-password">{{ t('login.password') }}</label>
                <input id="register-password" v-model="password" name="password" type="password"
                    aria-describedby="password-hint" autocomplete="new-password" />
                <small id="password-hint">{{ t('login.passwordHint') }}</small>
            </div>
            <div class="field">
                <label for="register-repeated-password">{{ t('login.repeatPassword') }}</label>
                <input id="register-repeated-password" v-model="repeatedPassword" name="repeatedPassword" type="password"
                    autocomplete="new-password" />
            </div>

            <div v-if="hasGuestGames" class="link-games">
                <label>
                    <input v-model="linkGames" name="linkGames" type="checkbox" />
                    {{ t('login.linkGames') }}
                </label>
                <div v-if="linkGames" class="field">
                    <label for="register-link-pseudo">{{ t('login.linkPseudo') }}</label>
                    <input id="register-link-pseudo" v-model="linkPseudo" name="linkPseudo" type="text" autocomplete="off" />
                </div>
            </div>

            <div class="button-group">
                <button type="submit" class="primary">{{ t('login.register') }}</button>
                <button type="button" @click="router.push('/')">{{ t('login.cancel') }}</button>
            </div>
        </template>
        <div v-if="userStore.error" class="banner error-message" role="alert">{{ userStore.error }}</div>
    </form>

  </div>
</template>

<style lang="scss">

@use "./../../variables.scss";

.login-view .form {
    display: flex;
    flex-direction: column;
    gap: 1rem;
    padding: 2rem 4rem;

    width: 50%;
    margin: auto;
    border-radius: 20px;
    background-color: var(--bg-highlight);

    button {
        padding: 0.5rem 1rem;
    }

    .field {
        display: flex;
        flex-direction: column;
        gap: 0.25rem;
    }

    .button-group {
        justify-content: center;
    }
}

@media (max-width:  variables.$breakPointMedium) {
    .login-view .form {
        width: 100%;
        padding: 1rem;
    }
}
</style>