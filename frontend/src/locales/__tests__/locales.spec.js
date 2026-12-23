import { describe, it, expect } from 'vitest'
import enUS from '../en-US.json'
import frFR from '../fr-FR.json'

// all the texts by path, e.g. { 'verb.play': 'Play' }
const flatten = (obj, prefix = '') => Object.entries(obj).reduce((texts, [key, value]) => (
  typeof value === 'object'
    ? { ...texts, ...flatten(value, `${prefix}${key}.`) }
    : { ...texts, [prefix + key]: value }), {})

const params = (text) => (text.match(/\{\w+\}/g) || []).sort()

describe('Locale files', () => {
  const en = flatten(enUS)
  const fr = flatten(frFR)

  it('have the same keys', () => {
    expect(Object.keys(fr).sort()).toEqual(Object.keys(en).sort())
  })

  it('use the same parameters', () => {
    for (const key of Object.keys(en)) {
      expect(params(fr[key]), key).toEqual(params(en[key]))
    }
  })
})
