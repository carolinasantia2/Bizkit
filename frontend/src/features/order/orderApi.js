/*
  Calls for the menu and order endpoints in docs/api.md (Scenario 1), through
  the shared client, so errors arrive as ApiError with the agreed { code, message }.

  Until the backend's menu endpoints (#14) are merged, set VITE_SAMPLE_MENU=true
  in frontend/.env.local to browse the sample menu in sampleMenu.js instead.
  Adding, removing and sending always go to the real backend.
*/
import { api } from '../../api/client.js'
import { sampleMenu, samplePrice } from './sampleMenu.js'

const USE_SAMPLE_MENU = import.meta.env.VITE_SAMPLE_MENU === 'true'

/**
 * The server who opens new checks. Signing in is out of scope for this version,
 * so the demo runs as one server from the seed data (Sam Chen, employee 3),
 * the same one the api.md examples use.
 */
export const SIGNED_IN_SERVER = { serverId: 3, name: 'Sam Chen' }

export const orderApi = {
  /** The root MenuNode: Menu, then Food and Drinks, groups, items and add-ons. */
  getMenu: () => (USE_SAMPLE_MENU ? Promise.resolve(sampleMenu) : api.get('/menu')),

  /** { entryId, name, basePriceCents, addOns, unitPriceCents } for one item and its chosen add-ons. */
  getPrice: (entryId, addOnIds = []) => {
    if (USE_SAMPLE_MENU) return Promise.resolve(samplePrice(entryId, addOnIds))
    const query = addOnIds.length > 0 ? `?addOnIds=${addOnIds.join(',')}` : ''
    return api.get(`/menu/items/${entryId}/price${query}`)
  },

  /** ChangeResult with the new, empty check. */
  openCheck: (tableId, guestCount, serverId = SIGNED_IN_SERVER.serverId) =>
    api.post('/checks', { tableId, serverId, guestCount }),

  /** ChangeResult with the updated check; the item joins the end of its course as HELD. */
  addItem: (checkId, { menuItemId, addOnIds = [], courseId = null, quantity = 1, specialRequest = null }) =>
    api.post(`/checks/${checkId}/items`, { menuItemId, addOnIds, courseId, quantity, specialRequest }),

  /** ChangeResult; only HELD items can be removed. */
  removeItem: (checkId, orderItemId) => api.delete(`/checks/${checkId}/items/${orderItemId}`),

  /** ChangeResult; courseIds null sends every held item on the check. Not undoable. */
  send: (checkId, courseIds = null) => api.post(`/checks/${checkId}/send`, { courseIds }),
}

/** Every item under a menu node, in menu order (for search results). */
export function itemsUnder(node) {
  if (node.type === 'ITEM') return [node]
  return node.children.flatMap(itemsUnder)
}

/** Categories directly under a node, such as Food and Drinks, or Starters and Burgers. */
export function categoriesOf(node) {
  return node?.children.filter((child) => child.type === 'CATEGORY') ?? []
}
