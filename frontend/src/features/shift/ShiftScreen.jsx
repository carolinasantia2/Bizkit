import { useEffect, useState } from 'react'
import Dialog from '../../components/Dialog.jsx'
import { formatCents } from '../floor/floorApi.js'
import { closeShift, getShiftReport, getShiftSortTiming, getShiftSummary, getUndoState } from './shiftApi.js'
import './shift.css'

/*
  The app has no login flow. employeeId 1 is sent for actions that need a
  person (opening a check, closing the shift) as a placeholder for the
  "person shown in the top bar" rule in docs/api.md section 1.
*/
const EMPLOYEE_ID = 1

/** Brunch → Dinner → Brunch cycle (the seed only uses these two names). */
function nextName(current) {
  return current === 'Brunch' ? 'Dinner' : 'Brunch'
}

/** Convert microseconds to a millisecond string with sensible precision:
 *  < 10 ms → 2 decimals, < 100 ms → 1 decimal, ≥ 100 ms → whole number. */
function formatMs(micros) {
  if (micros == null) return '—'
  const ms = micros / 1000
  if (ms < 10) return ms.toFixed(2)
  if (ms < 100) return ms.toFixed(1)
  return String(Math.round(ms))
}

/**
 * Close Shift screen, wireframes 3.1 to 3.3.
 *
 * refreshKey  bumped by App after every undo so the summary re-fetches
 *             (an undo can change open check totals).
 * onUndoStateChange  called whenever this screen gets a new UndoState,
 *             so the TopBar button stays in sync.
 * setSnackbar  shared snackbar from App.
 * onTabChange  navigate to another tab (Tables for "Review open tabs"
 *             and "Start next shift").
 */
export default function ShiftScreen({ refreshKey = 0, onUndoStateChange, setSnackbar, onTabChange }) {
  // ---- pre-close state ----
  // null = not yet fetched or fetch in-progress (screen shows nothing until data arrives)
  const [summary, setSummary] = useState(null)
  const [busy, setBusy] = useState(false)
  const [carryOverOpen, setCarryOverOpen] = useState(false)

  // ---- post-close state ----
  const [closedShiftId, setClosedShiftId] = useState(null)
  const [closeBanner, setCloseBanner] = useState(null)
  // null = not yet fetched; old data stays visible while a sort-change re-fetches
  const [report, setReport] = useState(null)
  const [sortBy, setSortBy] = useState('quantity')
  const [algorithm, setAlgorithm] = useState('merge')
  // null = not yet fetched; timing panel stays empty until data arrives
  const [timing, setTiming] = useState(null)

  // Fetch summary on mount and whenever refreshKey bumps (undo changes open checks).
  // Skipped once the shift is closed.
  // Loading is derived from summary === null; setState only in async callbacks to
  // satisfy react-hooks/set-state-in-effect.
  useEffect(() => {
    if (closedShiftId !== null) return undefined
    let cancelled = false
    getShiftSummary()
      .then((data) => {
        if (!cancelled) setSummary(data)
      })
      .catch((error) => {
        if (!cancelled) setSnackbar({ message: error.message, tone: 'error' })
      })
    return () => {
      cancelled = true
    }
  }, [refreshKey, closedShiftId, setSnackbar])

  // Fetch the report whenever the closed shift ID or sort controls change.
  // While a re-fetch is in progress the previous data stays visible (no loading
  // flash on sort changes); only the first fetch shows the loading paragraph.
  useEffect(() => {
    if (closedShiftId === null) return undefined
    let cancelled = false
    getShiftReport(closedShiftId, sortBy, algorithm)
      .then((data) => {
        if (!cancelled) setReport(data)
      })
      .catch((error) => {
        if (!cancelled) setSnackbar({ message: error.message, tone: 'error' })
      })
    return () => {
      cancelled = true
    }
  }, [closedShiftId, sortBy, algorithm, setSnackbar])

  // Fetch timing once per closed shift (separate from the report so sort
  // control changes don't re-time).
  useEffect(() => {
    if (closedShiftId === null) return undefined
    let cancelled = false
    getShiftSortTiming(closedShiftId)
      .then((data) => {
        if (!cancelled) setTiming(data)
      })
      .catch(() => {
        // Non-fatal: the timing card just stays empty.
      })
    return () => {
      cancelled = true
    }
  }, [closedShiftId])

  async function handleClose(carryOver = false) {
    if (!summary) return
    setBusy(true)
    try {
      const result = await closeShift(EMPLOYEE_ID, nextName(summary.shiftName), carryOver)
      setCarryOverOpen(false)
      setClosedShiftId(result.closedShiftId)
      setCloseBanner(result.message)
      // Addition 1: the close response always returns undo (stack was cleared).
      // Fall back to GET /undo in case the shape ever omits it.
      if (result.undo) {
        onUndoStateChange(result.undo)
      } else {
        getUndoState().then(onUndoStateChange).catch(() => {})
      }
    } catch (error) {
      if (error.code === 'OPEN_CHECKS_REMAIN') {
        setCarryOverOpen(true)
      } else {
        setSnackbar({ message: error.message, tone: 'error' })
      }
    } finally {
      setBusy(false)
    }
  }

  // ======== REPORT VIEW (3.3) ========
  if (closedShiftId !== null) {
    // Group the flat timing array into one row per itemCount (real shift rows come first).
    const timingRows = []
    const timingIdx = new Map()
    for (const t of timing ?? []) {
      if (!timingIdx.has(t.itemCount)) {
        timingIdx.set(t.itemCount, timingRows.length)
        timingRows.push({ itemCount: t.itemCount, insertion: null, merge: null })
      }
      const tr = timingRows[timingIdx.get(t.itemCount)]
      if (t.algorithm === 'insertion') tr.insertion = t.elapsedMicros
      else tr.merge = t.elapsedMicros
    }
    const realItemCount = timingRows.length > 0 ? timingRows[0].itemCount : null

    return (
      <div className="shift-screen">
        {closeBanner && <p className="shift-banner">{closeBanner}</p>}

        <div className="report-layout">
          {/* Left: items table */}
          <section className="report-items">
            <div className="report-items-head">
              <h2 className="report-panel-title">Items sold</h2>
              <div className="report-controls">
                <div className="shift-segmented" role="group" aria-label="Sort by">
                  <button
                    type="button"
                    className="shift-segment"
                    aria-pressed={sortBy === 'quantity'}
                    onClick={() => setSortBy('quantity')}
                  >
                    By quantity
                  </button>
                  <button
                    type="button"
                    className="shift-segment"
                    aria-pressed={sortBy === 'revenue'}
                    onClick={() => setSortBy('revenue')}
                  >
                    By revenue
                  </button>
                </div>
                <div className="shift-segmented" role="group" aria-label="Sort algorithm">
                  <button
                    type="button"
                    className="shift-segment"
                    aria-pressed={algorithm === 'merge'}
                    onClick={() => setAlgorithm('merge')}
                  >
                    Merge sort
                  </button>
                  <button
                    type="button"
                    className="shift-segment"
                    aria-pressed={algorithm === 'insertion'}
                    onClick={() => setAlgorithm('insertion')}
                  >
                    Insertion sort
                  </button>
                </div>
              </div>
            </div>

            {report === null ? (
              <p className="shift-loading">Loading…</p>
            ) : (
              <table className="report-table">
                <thead>
                  <tr>
                    <th>Item</th>
                    <th>Qty</th>
                    <th>Revenue</th>
                  </tr>
                </thead>
                <tbody>
                  {report.rows.map((row) => (
                    <tr key={row.menuItemId}>
                      <td>
                        <span className="report-rank">{row.rank}.&nbsp;</span>
                        {row.name}
                      </td>
                      <td>{row.quantity}</td>
                      <td>{formatCents(row.revenueCents)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </section>

          {/* Right: category totals + timing */}
          <div className="report-side">
            <section className="report-panel">
              <h2 className="report-panel-title">Sales by category</h2>
              <p className="report-panel-subtitle">Totalled over the menu tree</p>
              {report !== null && report.categoryTotals.length === 0 ? (
                <p className="report-empty-note">
                  Category totals appear once the menu tree is wired up.
                </p>
              ) : (
                <div className="category-list">
                  {report?.categoryTotals.map((cat) => (
                    <div key={cat.entryId} className="category-row">
                      <span>{cat.name}</span>
                      <span>{formatCents(cat.revenueCents)}</span>
                    </div>
                  ))}
                </div>
              )}
            </section>

            <section className="report-panel">
              <h2 className="report-panel-title">Sort timing comparison</h2>
              <p className="report-panel-subtitle">
                Same items, two algorithms. Insertion grows much faster as lists get longer.
              </p>
              {timing === null ? (
                <p className="shift-loading">Loading…</p>
              ) : (
                <table className="timing-table">
                  <thead>
                    <tr>
                      <th>Rows</th>
                      <th>Insertion (ms)</th>
                      <th>Merge (ms)</th>
                    </tr>
                  </thead>
                  <tbody>
                    {timingRows.map((row) => (
                      <tr key={row.itemCount}>
                        <td>
                          {row.itemCount === realItemCount
                            ? `${row.itemCount.toLocaleString()} (this shift)`
                            : row.itemCount.toLocaleString()}
                        </td>
                        <td>{formatMs(row.insertion)}</td>
                        <td>{formatMs(row.merge)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
          </div>
        </div>

        <div className="report-actions">
          <button
            type="button"
            className="button"
            aria-disabled="true"
            title="Printing: planned for a future version."
          >
            Print report
          </button>
          <button type="button" className="button button-primary" onClick={() => onTabChange('tables')}>
            Start next shift
          </button>
        </div>
      </div>
    )
  }

  // ======== SUMMARY VIEW (3.1) ========
  // Show nothing while the initial fetch is in-progress (same pattern as OrderScreen).
  if (summary === null) return null

  return (
    <div className="shift-screen">
      <header>
        <h1 className="shift-title">{summary.shiftName} shift</h1>
        <p className="shift-subhead">Open</p>
      </header>

      {/* Stat cards */}
      <div className="shift-cards">
        <div className="stat-card">
          <span className="stat-label">Paid checks</span>
          <span className="stat-value">{summary.paidCheckCount}</span>
        </div>
        <div className="stat-card">
          <span className="stat-label">Paid sales</span>
          <span className="stat-value">{formatCents(summary.paidTotalCents)}</span>
        </div>
        <div className="stat-card">
          <span className="stat-label">Open tabs</span>
          <span className="stat-value">{summary.openChecks.length}</span>
        </div>
      </div>

      {/* Check lists */}
      <div className="shift-lists">
        <section className="list-panel">
          <h2 className="list-panel-title">Paid checks</h2>
          {summary.paidCheckCount === 0 ? (
            <p className="list-panel-empty">No paid checks yet.</p>
          ) : (
            <p className="list-panel-empty">
              {summary.paidCheckCount} {summary.paidCheckCount === 1 ? 'check' : 'checks'} paid
              &nbsp;·&nbsp;{formatCents(summary.paidTotalCents)} total. Full list appears in the
              report after closing.
            </p>
          )}
        </section>

        <section className="list-panel">
          <h2 className="list-panel-title">Open tabs</h2>
          {summary.openChecks.length === 0 ? (
            <p className="list-panel-empty">No open tabs.</p>
          ) : (
            <ul className="check-list">
              {summary.openChecks.map((check) => (
                <li key={check.checkId} className="check-row">
                  <span>
                    Table {check.tableNumber}&nbsp;·&nbsp;{check.checkLabel}
                  </span>
                  <span>{formatCents(check.totalCents)}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {/* Close shift */}
      <div className="shift-close-row">
        <button
          type="button"
          className="button button-primary"
          disabled={busy}
          onClick={() => {
            if (summary.openChecks.length > 0) {
              setCarryOverOpen(true)
            } else {
              handleClose(false)
            }
          }}
        >
          Close shift
        </button>
      </div>

      {/* Carry-over dialog (3.2) */}
      <Dialog
        open={carryOverOpen}
        title={`${summary.openChecks.length} tab${summary.openChecks.length === 1 ? '' : 's'} are still open`}
        onClose={() => setCarryOverOpen(false)}
        actions={[
          {
            label: 'Review open tabs',
            variant: 'secondary',
            onClick: () => {
              setCarryOverOpen(false)
              onTabChange('tables')
            },
          },
          {
            label: 'Carry over and close shift',
            variant: 'primary',
            disabled: busy,
            onClick: () => handleClose(true),
          },
        ]}
      >
        <p>
          Close the {summary.shiftName.toLowerCase()} shift with the {summary.paidCheckCount}{' '}
          {summary.paidCheckCount === 1 ? 'check' : 'checks'} paid so far (
          {formatCents(summary.paidTotalCents)})? The open tabs move to the next shift unchanged.
        </p>
        <ul className="carry-over-list">
          {summary.openChecks.map((check) => (
            <li key={check.checkId} className="carry-over-row">
              <span>
                Table {check.tableNumber}&nbsp;·&nbsp;{check.checkLabel}
              </span>
              <span>{formatCents(check.totalCents)}</span>
            </li>
          ))}
        </ul>
      </Dialog>
    </div>
  )
}
