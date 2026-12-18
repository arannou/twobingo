import { describe, it, expect, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridParticipants from '../GridParticipants.vue'
import { useGridStore } from '../../../stores/grid'

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

const participations = {
  approved: [
    { id: 1, pseudo: 'Creator', color: '#e57373', creator: true },
    { id: 2, pseudo: 'Ann', color: '#64b5f6', creator: false },
  ],
  pending: [],
}

const mountParticipants = (isCreator) => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { grid: { participations } } })
  const gridStore = useGridStore(pinia)
  gridStore.fetchParticipations.mockResolvedValue(participations)
  gridStore.kickParticipation.mockResolvedValue(participations)
  const wrapper = mount(GridParticipants, {
    props: { gridId: 3, isCreator, joinMode: 'OPEN' },
    global: { plugins: [pinia] },
  })
  return { wrapper, gridStore }
}

const rowOf = (wrapper, pseudo) =>
  wrapper.findAll('.participant-list li').find((li) => li.text().includes(pseudo))

describe('GridParticipants kick action (TB-22)', () => {
  it('shows the kick button to the creator, except on their own row', () => {
    const { wrapper } = mountParticipants(true)

    expect(rowOf(wrapper, 'Ann').find('.kick-button').exists()).toBe(true)
    expect(rowOf(wrapper, 'Creator').find('.kick-button').exists()).toBe(false)
    expect(rowOf(wrapper, 'Creator').find('.participant-creator').exists()).toBe(true)
  })

  it('does not show the kick button to other players', () => {
    const { wrapper } = mountParticipants(false)

    expect(wrapper.find('.kick-button').exists()).toBe(false)
  })

  it('kicks the participant only after the confirmation', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    expect(gridStore.kickParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Ann').find('.confirm-kick').exists()).toBe(true)

    await rowOf(wrapper, 'Ann').find('.confirm-kick-yes').trigger('click')
    await flushPromises()

    expect(gridStore.kickParticipation).toHaveBeenCalledWith(3, 2)
    expect(wrapper.find('.confirm-kick').exists()).toBe(false)
  })

  it('does nothing when the creator cancels', async () => {
    const { wrapper, gridStore } = mountParticipants(true)

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-kick-no').trigger('click')

    expect(gridStore.kickParticipation).not.toHaveBeenCalled()
    expect(rowOf(wrapper, 'Ann').find('.kick-button').exists()).toBe(true)
  })

  it('shows the error when the kick fails', async () => {
    const { wrapper, gridStore } = mountParticipants(true)
    gridStore.kickParticipation.mockRejectedValue(new Error('Only an approved player can be removed.'))

    await rowOf(wrapper, 'Ann').find('.kick-button').trigger('click')
    await rowOf(wrapper, 'Ann').find('.confirm-kick-yes').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').text()).toBe('Only an approved player can be removed.')
  })
})
