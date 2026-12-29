import js from '@eslint/js'
import pluginVue from 'eslint-plugin-vue'
import globals from 'globals'

// only the rules that find mistakes: the formatting of the code is not checked
export default [
  { ignores: ['dist/', 'coverage/'] },
  js.configs.recommended,
  ...pluginVue.configs['flat/essential'],
  {
    languageOptions: { globals: globals.browser },
    rules: {
      // untrusted texts must never be displayed as HTML
      'vue/no-v-html': 'error',
      // Dashboard and Login are the names of pages
      'vue/multi-word-component-names': ['error', { ignores: ['Dashboard', 'Login'] }],
    },
  },
  {
    // the tests run in Node
    files: ['**/__tests__/**', '**/*.spec.js', '*.config.js'],
    languageOptions: { globals: globals.node },
  },
]
