/*
  Calls for the six floor endpoints in docs/api.md (Scenario 2), plus small
  display helpers. Every call goes through the shared client, so errors
  arrive as ApiError with the agreed { code, message }.
*/
import { api } from '../../api/client.js'

export const floorApi = {
  /** TableSummary[] in table-number order. */
  getTables: () => api.get('/tables'),

  /** Check[] for one table, in label order. */
  getChecks: (tableId) => api.get(`/tables/${tableId}/checks`),

  /** ChangeResult. */
  moveCourse: (checkId, orderItemIds, targetCourseId) =>
    api.post(`/checks/${checkId}/items/move-course`, { orderItemIds, targetCourseId }),

  /** ChangeResult plus result (NEW_CHECK, MERGED, CHOOSE_CHECK) and options. */
  moveTable: (orderItemIds, targetTableId, targetCheckId = null) =>
    api.post('/items/move-table', { orderItemIds, targetTableId, targetCheckId }),

  /** ChangeResult with the original check first, then the new one. */
  split: (checkId, orderItemIds) => api.post(`/checks/${checkId}/split`, { orderItemIds }),

  /** ChangeResult plus payment and warning. */
  pay: (checkId, payment) => api.post(`/checks/${checkId}/payments`, payment),

  /** Order endpoint (Carolina, #14): removes a held item. */
  removeItem: (checkId, orderItemId) => api.delete(`/checks/${checkId}/items/${orderItemId}`),
}

/** Formats integer cents for display only, e.g. 1350 -> "$13.50". */
export function formatCents(cents) {
  const sign = cents < 0 ? '-' : ''
  const abs = Math.abs(cents)
  return `${sign}$${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, '0')}`
}

/** "1 item", "3 items". */
export function plural(count, word) {
  return `${count} ${word}${count === 1 ? '' : 's'}`
}

/** Every order line on a check, with its course attached (for display and selection). */
export function itemsOf(check) {
  return check.courses.flatMap((course) =>
    course.items.map((item) => ({ ...item, courseId: course.courseId, courseName: course.courseName })),
  )
}

/** A check with a payment but a balance still due (docs/api.md section 6). */
export function isPartlyPaid(check) {
  return check.status === 'OPEN' && check.paidCents > 0
}

/** The display wording from docs/api.md section 6 and wireframe 2.7. */
export const RULE_TEXT = {
  lockedTitle: 'Items are locked on this check',
  partlyPaid:
    "This check has a payment, so items can't be taken off it. That needs a manager refund, which isn't part of this version.",
  sentItem: "Sent to kitchen. Removing it needs a void, which isn't part of this version.",
}
