import { createRouter, createWebHistory } from 'vue-router'
import Dashboard from '../components/Dashboard.vue'
import GridEditor from '../components/GridComponents/GridEditor.vue'
import GridPlayer from '../components/GridComponents/GridPlayer.vue'
import JoinGrid from '../components/GridComponents/JoinGrid.vue'
import Login from '../components/UserComponents/Login.vue'
import AboutPage from '../components/StaticPages/AboutPage.vue'
import LegalPage from '../components/StaticPages/LegalPage.vue'
import ContactPage from '../components/StaticPages/ContactPage.vue'
import CleanupPage from '../components/AdminComponents/CleanupPage.vue'

const routes = [
    {
        path: '/',
        name: 'Dashboard',
        component: Dashboard,
    },
    {
        path: '/grid-creator',
        name: 'GridCreator',
        component: GridEditor,
    },
    {
        path: '/grid-editor',
        name: 'GridEditor',
        component: GridEditor,
        props: true,
    },
    {
        path: '/play/:gridId',
        name: 'GridPlayer',
        component: GridPlayer,
        props: true,
    },
    {
        path: '/join/:shareURL',
        name: 'JoinGrid',
        component: JoinGrid,
        props: true,
    },
    {
        path: '/login',
        name: 'Login',
        component: Login,
        props: { mode: 'login' },
    },
    {
        path: '/register',
        name: 'Register',
        component: Login,
        props: { mode: 'register' },
    },
    {
        path: '/about',
        name: 'About',
        component: AboutPage,
    },
    {
        path: '/legal',
        name: 'Legal',
        component: LegalPage,
    },
    {
        path: '/contact',
        name: 'Contact',
        component: ContactPage,
    },
    {
        path: '/admin/cleanup',
        name: 'AdminCleanup',
        component: CleanupPage,
    },
]

const router = createRouter({
    history: createWebHistory(),
    routes,
    // the footer links are at the bottom: show the new page from its top
    scrollBehavior: (to, from, savedPosition) => savedPosition || { top: 0 },
})

export default router
