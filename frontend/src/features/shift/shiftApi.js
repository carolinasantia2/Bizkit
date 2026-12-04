/*
  Calls for the shift endpoints (GET /shifts/current/summary,
  POST /shifts/current/close, GET /shifts/{id}/report,
  GET /shifts/{id}/sort-timing) and the undo endpoints
  (GET /undo, POST /undo, POST /undo/skip).
  Every call goes through the shared client, so errors arrive as
  ApiError with { code, message }.
*/
import { api } from '../../api/client.js'

/** ShiftSummary for the summary cards. */
export function getShiftSummary() {
  return api.get('/shifts/current/summary')
}

/**
 * Close the open shift.
 * carryOver must be true if the shift has open checks; the frontend
 * sends false first so a 409 OPEN_CHECKS_REMAIN triggers the dialog.
 */
export function closeShift(employeeId, nextShiftName, carryOver) {
  return api.post('/shifts/current/close', { carryOver, employeeId, nextShiftName })
}

/** Report rows sorted by quantity or revenue, with category totals. */
export function getShiftReport(shiftId, sortBy = 'quantity', algorithm = 'merge') {
  return api.get(`/shifts/${shiftId}/report?sortBy=${sortBy}&algorithm=${algorithm}`)
}

/** Timing comparison for both algorithms at several list sizes. */
export function getShiftSortTiming(shiftId) {
  return api.get(`/shifts/${shiftId}/sort-timing`)
}

/** Current UndoState for the top-bar button. */
export function getUndoState() {
  return api.get('/undo')
}

/** Reverses the most recent undoable action. Returns ChangeResult. */
export function postUndo() {
  return api.post('/undo')
}

/** Discards a blocked entry without reversing anything. Returns UndoState. */
export function postUndoSkip() {
  return api.post('/undo/skip')
}
