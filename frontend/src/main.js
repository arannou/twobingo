import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createI18n } from 'vue-i18n'
import router from './router'
// the fonts are files of the site: no request to another server (TB-25)
import '@fontsource/fredoka/latin-600.css'
import '@fontsource/fredoka/latin-ext-600.css'
import '@fontsource/nunito/latin-400.css'
import '@fontsource/nunito/latin-ext-400.css'
import '@fontsource/nunito/latin-700.css'
import '@fontsource/nunito/latin-ext-700.css'
import './style.scss'
import App from './App.vue'
import enUS from './locales/en-US.json'
import frFR from './locales/fr-FR.json'

const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    messages: {
        'en-US': enUS,
        'fr-FR': frFR,
    },
})

const app = createApp(App)

app.use(createPinia())
app.use(router)
app.use(i18n)
app.mount('#app')
