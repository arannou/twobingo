import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridCard from '../GridCard.vue'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

const mountCard = (grid, currentUser = { username: 'ann' }) => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { user: { currentUser } } })
  return mount(GridCard, { props: { grid }, global: { plugins: [pinia] } })
}

const grid = (isArchived) => ({ id: 1, name: 'My grid', creatorUsername: 'ann', shareURL: 'share-1', isArchived })

describe('GridCard', () => {
  it('shows the edit button for a grid that is not archived', () => {
    const wrapper = mountCard(grid(false))

    expect(wrapper.find('.edit-button').exists()).toBe(true)
  })

  it('hides the edit button for an archived grid (TBBUG-010)', () => {
    const wrapper = mountCard(grid(true))

    expect(wrapper.find('.edit-button').exists()).toBe(false)
    // the creator can still unarchive it
    expect(wrapper.text()).toContain('verb.unarchive')
  })

  it('hides the edit button for an anonymous player', () => {
    const wrapper = mountCard(grid(false), {})

    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows a pending badge and no play nor edit button for a pending player (TBBUG-008)', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'PENDING' })

    expect(wrapper.find('.pending-badge').exists()).toBe(true)
    expect(wrapper.find('.pending-message').exists()).toBe(true)
    expect(wrapper.find('.play-button').exists()).toBe(false)
    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows a removed badge and no play button for a kicked player', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'KICKED' })

    expect(wrapper.find('.kicked-badge').exists()).toBe(true)
    expect(wrapper.find('.play-button').exists()).toBe(false)
  })

  it('shows a banned badge and no play nor edit button for a banned player (TB-22)', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'BANNED' })

    expect(wrapper.find('.banned-badge').exists()).toBe(true)
    expect(wrapper.find('.kicked-badge').exists()).toBe(false)
    expect(wrapper.find('.play-button').exists()).toBe(false)
    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows the play button for an approved player', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'APPROVED' })

    expect(wrapper.find('.play-button').exists()).toBe(true)
    expect(wrapper.find('.pending-badge').exists()).toBe(false)
  })
})
