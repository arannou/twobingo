import { describe, it, expect, beforeEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { currentLocale, errorFromResponse, translateError } from '../apiError'
import enUS from '../../locales/en-US.json'
import frFR from '../../locales/fr-FR.json'

function response(status, text) {
  return { ok: false, status, text: () => Promise.resolve(text) }
}

// codes of the backend enum, to check that the frontend translates all of them
function backendCodes() {
  // the tests run from the frontend folder
  const path = resolve(process.cwd(), '../src/main/java/com/twobingo/exceptions/ErrorCode.java')
  return [...readFileSync(path, 'utf8').matchAll(/"(E\d{3}-[a-z0-9-]+)"/g)].map((match) => match[1])
}

describe('translateError', () => {
  it('translates a code in English and in French', () => {
    expect(translateError('E005-pseudo-used', 'backend text', 'en-US')).toBe(enUS.errors['E005-pseudo-used'])
    expect(translateError('E005-pseudo-used', 'backend text', 'fr-FR')).toBe(frFR.errors['E005-pseudo-used'])
  })

  it('uses the backend message for an unknown code, then a generic text', () => {
    expect(translateError('E999-unknown', 'backend text', 'en-US')).toBe('backend text')
    expect(translateError('E999-unknown', undefined, 'fr-FR')).toBe(frFR.errors.generic)
    expect(translateError(null, null, 'xx-XX')).toBe(enUS.errors.generic)
  })
})

describe('currentLocale', () => {
  beforeEach(() => localStorage.clear())

  it('reads the language saved by the app, English by default', () => {
    expect(currentLocale()).toBe('en-US')
    localStorage.setItem('locale', 'fr-FR')
    expect(currentLocale()).toBe('fr-FR')
    localStorage.setItem('locale', 'de-DE')
    expect(currentLocale()).toBe('en-US')
  })
})

describe('errorFromResponse', () => {
  beforeEach(() => localStorage.clear())

  it('reads the code of a JSON error and translates it', async () => {
    const error = await errorFromResponse(
      response(404, JSON.stringify({ code: 'E010-grid-not-found', message: 'Grid not found' })), 'Failed')

    expect(error.code).toBe('E010-grid-not-found')
    expect(error.status).toBe(404)
    expect(error.message).toBe(enUS.errors['E010-grid-not-found'])
  })

  it('keeps the raw text when the answer is not JSON with a code', async () => {
    const plain = await errorFromResponse(response(500, 'Server error'), 'Failed to fetch')
    const empty = await errorFromResponse(response(403, ''), 'Failed to fetch')
    const otherJson = await errorFromResponse(response(400, '{"error":"x"}'), 'Failed')

    expect(plain.message).toBe('Failed to fetch: Server error')
    expect(plain.code).toBeUndefined()
    expect(empty.message).toBe('Failed to fetch')
    expect(otherJson.message).toBe('Failed: {"error":"x"}')
  })
})

describe('error translations', () => {
  it('have the same keys in English and in French', () => {
    expect(Object.keys(frFR.errors).sort()).toEqual(Object.keys(enUS.errors).sort())
  })

  it('cover every error code of the backend', () => {
    const codes = backendCodes()
    expect(codes.length).toBeGreaterThan(20)
    for (const code of codes) {
      expect(enUS.errors[code], code).toBeTruthy()
      expect(frFR.errors[code], code).toBeTruthy()
    }
  })
})
