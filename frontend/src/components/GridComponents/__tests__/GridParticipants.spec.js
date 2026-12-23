import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridParticipants from '../GridParticipants.vue'
import { useGridStore } from '../../../stores/grid'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key, params) => (params ? `${key} ${params.pseudo}` : key) }) }))

enableAutoUnmount(afterEach)

const participations = {
  approved: [
    { id: 1, pseudo: 'Creator', color: '#e57373', creator: true },
    { id: 2, pseudo: 'Ann', color: '#64b5f6', creator: false },
  ],
  pending: [
    { id: 3, pseudo: 'Bob', color: '#81c784', creator: false },
  ],
}

const mountParticipants = (isCreator, joinMode = 'APPROVAL') => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { grid: { participations } } })
  const gridStore = useGridStore(pinia)
  gridStore.fetchParticipations.mockResolvedValue(participations)
  gridStore.kickParticipation.mockResolvedValue(participations)
  gridStore.banParticipation.mockResolvedValue(participations)
  const wrapper = mount(GridParticipants, {
    props: { gridId: 3, isCreator, joinMode },
    attachTo: document.body,
    global: { plugins: [pinia] },
  })
  return { wrapper, gridStore }
}

const rowOf = (wrapper, pseudo) =>
  wrapper.findAll('.participant-list li').find((li) => li.text().includes(pseudo))

describe('GridParticipants kick action (TB-22)', () => {
  it('shows the kick button to the creator in APPROVAL mode, except on their own row', () => {
    const { wrapper } = mountParticipants(true)

    expect(rowOf(wrapper, 'Ann').find('.kick-button').exists()).toBe(true)
    expect(rowOf(wrapper, 'Creator').find('.kick-button').exists()).toBe(false)
    expect(rowOf(wrapper, 'Creator').find('.participant-creator').exists()).toBe(true)
  })

  it('does not show the kick button in OPEN mode', () => {
    const { wrapper } = mountParticipants(true, 'OPEN')

    expect(wrapper.find('.kick-button').exists()).toBe(false)
  })

  it('does not show the kick and ban buttons to other players', () => {
    const { wrapper } = mountParticipants(false)

    expect(wrapper.find('.kick-button').exists()).toBe(false)
    expect(wrapper.find('.ban-button').exists()).toBe(false)
  })

  it('kicks the participant only after the confirmation', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    expect(gridStore.kickParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Ann').find('.confirm-kick').text()).toContain('gridPlayer.kickConfirm')

    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(gridStore.kickParticipation).toHaveBeenCalledWith(3, 2)
    expect(gridStore.banParticipation).not.toHaveBeenCalled()
    expect(wrapper.find('.confirm').exists()).toBe(false)
  })

  it('does nothing when the creator cancels', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-no').trigger('click')

    expect(gridStore.kickParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Ann').find('.kick-button').exists()).toBe(true)
  })

  it('shows the error when the kick fails', async () => {
    const { wrapper, gridStore } = mountParticipants(true)
    gridStore.kickParticipation.mockRejectedValue(new Error('Only an approved player can be removed.'))

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').text()).toBe('Only an approved player can be removed.')
  })
})

describe('GridParticipants ban action (TB-22)', () => {
  it.each(['OPEN', 'APPROVAL'])('shows the ban button to the creator in %s mode, except on their own row',
    (joinMode) => {
      const { wrapper } = mountParticipants(true, joinMode)

      expect(rowOf(wrapper, 'Ann').find('.ban-button').exists()).toBe(true)
      expect(rowOf(wrapper, 'Creator').find('.ban-button').exists()).toBe(false)
    })

  it('bans an approved participant only after the confirmation', async () => {
    const { wrapper, gridStore } = mountParticipants(true, 'OPEN')

    await rowOf(wrapper, 'Ann').find('.ban-button').trigger('click')
    expect(gridStore.banParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Ann').find('.confirm-ban').text()).toContain('gridPlayer.banConfirm')

    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(gridStore.banParticipation).toHaveBeenCalledWith(3, 2)
    expect(gridStore.kickParticipation).not.toHaveBeenCalled()
    expect(wrapper.find('.confirm').exists()).toBe(false)
  })

  it('bans a pending participant after the confirmation', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Bob').find('.ban-button').trigger('click')
    expect(rowOf(wrapper, 'Bob').find('.confirm-ban').exists()).toBe(true)
    await rowOf(wrapper, 'Bob').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(gridStore.banParticipation).toHaveBeenCalledWith(3, 3)
  })

  it('does nothing when the creator cancels the ban', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Bob').find('.ban-button').trigger('click')
    await rowOf(wrapper, 'Bob').find('.confirm-no').trigger('click')

    expect(gridStore.banParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Bob').find('.ban-button').exists()).toBe(true)
  })

  it('shows the error when the ban fails', async () => {
    const { wrapper, gridStore } = mountParticipants(true)
    gridStore.banParticipation.mockRejectedValue(new Error('This player is already banned.'))

    await rowOf(wrapper, 'Ann').find('.ban-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').text()).toBe('This player is already banned.')
  })
})

describe('GridParticipants accessibility (TB-11)', () => {
  it('names the action buttons with the participant', () => {
    const { wrapper } = mountParticipants(true)
    const names = (pseudo) => rowOf(wrapper, pseudo).findAll('button').map((button) => button.attributes('aria-label'))

    expect(names('Ann')).toEqual(['gridPlayer.actions.kick Ann', 'gridPlayer.actions.ban Ann'])
    expect(names('Bob')).toEqual(
      ['gridPlayer.actions.approve Bob', 'gridPlayer.actions.reject Bob', 'gridPlayer.actions.ban Bob'])
  })

  it.each([['English', enUS], ['French', frFR]])('keeps the visible text in the button names in %s', (_, texts) => {
    for (const action of ['approve', 'reject', 'kick', 'ban']) {
      expect(texts.gridPlayer.actions[action]).toContain(texts.verb[action])
    }
  })

  it('moves the focus into the confirmation, and back to the button on Escape', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.ban-button').trigger('click')
    await flushPromises()
    const no = rowOf(wrapper, 'Ann').find('.confirm-no')
    expect(document.activeElement).toBe(no.element)

    await no.trigger('keydown', { key: 'Escape' })
    await flushPromises()
    expect(wrapper.find('.confirm').exists()).toBe(false)
    expect(document.activeElement).toBe(rowOf(wrapper, 'Ann').find('.ban-button').element)
    expect(gridStore.banParticipation).not.toHaveBeenCalled()
  })

  it('does not lose the focus after a confirmed action', async () => {
    const { wrapper } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(document.activeElement).toBe(wrapper.find('h3').element)
  })

  it('announces an error and gives the focus back to the button', async () => {
    const { wrapper, gridStore } = mountParticipants(true)
    gridStore.kickParticipation.mockRejectedValue(new Error('Server error'))

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-yes').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').attributes('role')).toBe('alert')
    expect(document.activeElement).toBe(rowOf(wrapper, 'Ann').find('.kick-button').element)
  })
})
