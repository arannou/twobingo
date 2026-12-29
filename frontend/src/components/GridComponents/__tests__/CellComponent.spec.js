import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import CellComponent from '../CellComponent.vue'

vi.mock('vue-i18n', () => ({
  useI18n: () => ({ t: (key, params) => [key, params?.position, params?.content].filter(Boolean).join(' ') }),
}))

enableAutoUnmount(afterEach)

const cell = (overrides = {}) => ({ id: 10, content: 'Free coffee', position: 3, isChecked: false, ...overrides })

const mountCell = (props) => mount(CellComponent, {
  props: { data: cell(), position: 3, ...props },
  attachTo: document.body,
})

describe('CellComponent in play mode (TB-11)', () => {
  const mountPlayed = (props) => mountCell({ editable: false, ...props })

  it('has one checkbox, named by the text of the cell', () => {
    const wrapper = mountPlayed()

    expect(wrapper.findAll('input')).toHaveLength(1)
    expect(wrapper.find('button').exists()).toBe(false)
    const checkbox = wrapper.find('input[type="checkbox"]')
    expect(checkbox.element.labels[0].textContent.trim()).toBe('Free coffee')
    expect(checkbox.attributes('aria-label')).toBeUndefined()
  })

  it.each(['.cell-component', '.cell-component span', 'input'])('toggles once for a click on %s', async (target) => {
    const wrapper = mountPlayed()

    await wrapper.find(target).trigger('click')
    expect(wrapper.emitted('check')).toEqual([[true]])
    expect(wrapper.find('input').element.checked).toBe(true)
    expect(wrapper.find('.cell-component').classes()).toContain('checked')

    await wrapper.find(target).trigger('click')
    expect(wrapper.emitted('check')).toEqual([[true], [false]])
    expect(wrapper.find('.cell-component').classes()).not.toContain('checked')
  })

  it('uses a smaller text for a long word and for many words (TB-25)', () => {
    const scaleOf = (content) => Number(
      mountPlayed({ data: cell({ content }) }).find('.cell-component').element.style.getPropertyValue('--text-scale'))

    expect(scaleOf('Rain')).toBeGreaterThan(scaleOf('Congratulations'))
    expect(scaleOf('A cow')).toBeGreaterThan(scaleOf('A cow in the middle of the road'))
    // an empty text and a cell without data keep a valid size
    expect(scaleOf('')).toBeGreaterThan(0)
    expect(scaleOf(null)).toBeGreaterThan(0)
  })

  it('cannot be toggled when it is read-only', async () => {
    const wrapper = mountPlayed({ readonly: true })
    expect(wrapper.find('input').element.disabled).toBe(true)

    await wrapper.find('.cell-component').trigger('click')

    expect(wrapper.emitted('check')).toBeUndefined()
    expect(wrapper.find('input').element.checked).toBe(false)
  })

  it('follows a remote change without emitting', async () => {
    const wrapper = mountPlayed()

    await wrapper.setProps({ data: cell({ isChecked: true, content: 'New text' }) })

    expect(wrapper.find('input').element.checked).toBe(true)
    expect(wrapper.text()).toBe('New text')
    expect(wrapper.emitted('check')).toBeUndefined()
  })

  it('goes back when the store reverts a failed toggle', async () => {
    const wrapper = mountPlayed()
    await wrapper.find('input').trigger('click')
    await wrapper.setProps({ data: cell({ isChecked: true }) })

    await wrapper.setProps({ data: cell({ isChecked: false }) })

    expect(wrapper.find('input').element.checked).toBe(false)
    expect(wrapper.emitted('check')).toHaveLength(1)
  })

  it('is named by its number when it has no text', () => {
    for (const data of [undefined, cell({ content: '' })]) {
      expect(mountPlayed({ data }).find('input').attributes('aria-label')).toBe('cell.label 3')
    }
  })
})

describe('CellComponent in edit mode (TB-11)', () => {
  const open = async (wrapper) => {
    await wrapper.find('button').trigger('click')
    await flushPromises()
    return wrapper.find('.content-input')
  }

  it('has a button and no checkbox', () => {
    const wrapper = mountCell()

    expect(wrapper.find('input[type="checkbox"]').exists()).toBe(false)
    expect(wrapper.find('button').attributes('type')).toBe('button')
    expect(wrapper.find('button').text()).toBe('Free coffee')
    expect(wrapper.find('button').attributes('aria-label')).toBe('cell.edit 3 Free coffee')
  })

  it('shows the position of a cell without data', () => {
    const wrapper = mountCell({ data: undefined })

    expect(wrapper.find('button').text()).toBe('3')
    expect(wrapper.find('button').attributes('aria-label')).toBe('cell.editEmpty 3')
    expect(wrapper.find('.content-input').attributes('name')).toBe('cell-content-3')
  })

  it('opens the labelled input and gives it the focus', async () => {
    const input = await open(mountCell())

    expect(input.isVisible()).toBe(true)
    expect(input.attributes('aria-label')).toBe('cell.label 3')
    expect(document.activeElement).toBe(input.element)
  })

  it('keeps the text with Enter, emits once and gives the focus back to the button', async () => {
    const wrapper = mountCell()
    const input = await open(wrapper)
    await input.setValue('Tea')

    await input.trigger('keydown', { key: 'Enter' })
    await flushPromises()

    expect(input.isVisible()).toBe(false)
    expect(wrapper.emitted('update:cell')).toHaveLength(1)
    expect(wrapper.emitted('update:cell')[0][0].content).toBe('Tea')
    expect(document.activeElement).toBe(wrapper.find('button').element)
  })

  it.each([
    ['the previous text', undefined, 'Free coffee'],
    ['the position of a cell without data', { data: undefined }, '3'],
  ])('goes back to %s with Escape, without emitting', async (_, props, expected) => {
    const wrapper = mountCell(props)
    const input = await open(wrapper)
    await input.setValue('Tea')

    await input.trigger('keydown', { key: 'Escape' })
    await flushPromises()

    expect(input.isVisible()).toBe(false)
    expect(wrapper.find('button').text()).toBe(expected)
    expect(wrapper.emitted('update:cell')).toBeUndefined()
    expect(document.activeElement).toBe(wrapper.find('button').element)
  })

  it('goes back to the last text kept with Enter', async () => {
    const wrapper = mountCell()
    for (const [text, key] of [['Tea', 'Enter'], ['Milk', 'Escape']]) {
      const input = await open(wrapper)
      await input.setValue(text)
      await input.trigger('keydown', { key })
      await flushPromises()
    }

    expect(wrapper.find('button').text()).toBe('Tea')
    expect(wrapper.emitted('update:cell')).toHaveLength(1)
  })

  it('stays open when Enter chooses a suggestion of an input method', async () => {
    const wrapper = mountCell()
    const input = await open(wrapper)

    await input.trigger('keydown', { key: 'Enter', isComposing: true })

    expect(input.isVisible()).toBe(true)
    expect(wrapper.emitted('update:cell')).toBeUndefined()
  })

  it('closes on blur without taking the focus back', async () => {
    const other = document.body.appendChild(document.createElement('button'))
    const wrapper = mountCell()
    const input = await open(wrapper)

    other.focus()
    await flushPromises()

    expect(input.isVisible()).toBe(false)
    expect(wrapper.emitted('update:cell')).toHaveLength(1)
    expect(document.activeElement).toBe(other)
    other.remove()
  })

  it('cannot be opened when it is read-only', async () => {
    const wrapper = mountCell({ readonly: true })

    const input = await open(wrapper)

    expect(input.isVisible()).toBe(false)
  })
})
