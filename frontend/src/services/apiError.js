// Errors of the backend API. The backend answers { code: 'E005-pseudo-used', message: '...' };
// the code is translated with the "errors" section of the locale files (docs/technical/error-codes.md).
import enUS from '../locales/en-US.json';
import frFR from '../locales/fr-FR.json';

const MESSAGES = { 'en-US': enUS, 'fr-FR': frFR };
const DEFAULT_LOCALE = 'en-US';

export const INVALID_TOKEN_CODE = 'E001-invalid-token';

// the language chosen in the app (saved by App.vue)
export function currentLocale() {
    try {
        const locale = localStorage.getItem('locale');
        return MESSAGES[locale] ? locale : DEFAULT_LOCALE;
    } catch {
        return DEFAULT_LOCALE;
    }
}

// translated text of an error code; else the message of the backend; else a generic text
export function translateError(code, backendMessage, locale = currentLocale()) {
    const errors = (MESSAGES[locale] ?? MESSAGES[DEFAULT_LOCALE]).errors;
    if (code && errors[code]) {
        return errors[code];
    }
    return backendMessage || errors.generic;
}

// error of an account session that is over, without an answer of the backend (TBBUG-022)
export function invalidTokenError() {
    const error = new Error(translateError(INVALID_TOKEN_CODE));
    error.code = INVALID_TOKEN_CODE;
    return error;
}

// build the Error to throw for a failed response. With a code, the message is the translated text
// and error.code is set. Without a code (old or unexpected answer), the raw text is kept.
export async function errorFromResponse(response, fallbackMessage) {
    const text = await response.text();
    let body = null;
    try {
        body = JSON.parse(text);
    } catch {
        // not JSON: plain text answer
    }
    let error;
    if (body && typeof body.code === 'string') {
        error = new Error(translateError(body.code, body.message));
        error.code = body.code;
    } else {
        error = new Error(text ? `${fallbackMessage}: ${text}` : fallbackMessage);
    }
    error.status = response.status;
    return error;
}
