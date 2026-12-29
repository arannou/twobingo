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
    <form class="panel panel-narrow form" @submit.prevent="submit()">
        <template v-if="mode === 'login'">
            <h2>{{ t('login.login') }}</h2>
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
            <RouterLink to="/register">{{ t('login.noAccount') }}</RouterLink>
        </template>
        <template v-else>
            <h2>{{ t('login.register') }}</h2>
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
            <RouterLink to="/login">{{ t('login.haveAccount') }}</RouterLink>
        </template>
        <div v-if="userStore.error" class="banner error-message" role="alert">{{ userStore.error }}</div>
    </form>

  </div>
</template>

<style lang="scss">
.login-view .form {
    display: flex;
    flex-direction: column;
    gap: 1rem;

    // the title is in the middle, the fields are easier to read from the left
    .field,
    .link-games {
        display: flex;
        flex-direction: column;
        gap: 0.25rem;
        text-align: left;
    }

    label {
        font-weight: 700;
    }

    .link-games {
        gap: 0.75rem;
        padding: 1rem;
        border-radius: var(--radius-small);
        background: var(--paper-soft);

        > label {
            display: flex;
            align-items: center;
            gap: 0.75rem;
        }
    }

    .button-group {
        justify-content: center;
        margin: 0.25rem 0 0;
    }

    .banner {
        margin: 0;
    }

    a {
        align-self: center;
        padding: 0.7rem 0;
    }
}
</style>
