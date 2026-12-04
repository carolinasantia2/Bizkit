import { useEffect, useState } from 'react'
import CheckPanel from '../floor/CheckPanel.jsx'
import PayPanel from '../floor/PayPanel.jsx'
import { ChecksOnTablePanel, LockedPanel, SelectionPanel } from '../floor/ActionPanels.jsx'
import { RULE_TEXT, floorApi, formatCents, isPartlyPaid, itemsOf, plural } from '../floor/floorApi.js'
import MenuPanel from './MenuPanel.jsx'
import { orderApi } from './orderApi.js'
import './order.css'

/**
 * The Order tab: the check on the left, and a right side that changes with
 * what the server is doing (wireframes 1.2 to 1.4 and 2.1 to 2.7):
 *
 *   menu    the menu browser and add-on panel (1.2 to 1.4, #17)
 *   select  "2 items selected": move to a course or table, or split (2.1)
 *   locked  "Change items", disabled because the check has a payment (2.7)
 *   pay     "Pay Check 1" with the open-checks warning (2.6)
 *   split   the original and the new check side by side, plus the table's checks (2.5)
 *
 * Under the check: Hold keeps new items held and goes back to Tables, Stay
 * sends them and stays here, Send sends them and goes back to Tables (1.2).
 */
export default function OrderScreen({
  tableId,
  checkId,
  refreshKey = 0,
  highlight,
  onActiveCheck,
  onStartMove,
  onResult,
  onError,
  onBackToTables,
  onNewCheck,
}) {
  const [checks, setChecks] = useState(null)
  const [activeId, setActiveId] = useState(checkId)
  const [mode, setMode] = useState('menu')
  const [selected, setSelected] = useState(new Set())
  const [pairId, setPairId] = useState(null)
  const [highlightIds, setHighlightIds] = useState(highlight ? new Set(highlight) : new Set())
  // Short labels under highlighted items, such as "Just added" (1.4).
  const [notes, setNotes] = useState(new Map())
  const [busy, setBusy] = useState(false)
  const [reloads, setReloads] = useState(0)

  useEffect(() => {
    if (tableId == null) return undefined
    let cancelled = false
    floorApi
      .getChecks(tableId)
      .then((list) => {
        if (!cancelled) setChecks(list)
      })
      .catch((error) => {
        if (!cancelled) onError(error)
      })
    return () => {
      cancelled = true
    }
  }, [tableId, refreshKey, reloads, onError])

  // Keep the active check valid after a reload (it may have been paid or closed).
  const active = checks?.find((check) => check.checkId === activeId) ?? checks?.[0] ?? null
  const pair = checks?.find((check) => check.checkId === pairId && check.checkId !== active?.checkId) ?? null
  const others = checks?.filter((check) => check.checkId !== active?.checkId) ?? []

  const serverName = active?.serverName ?? null
  useEffect(() => {
    onActiveCheck?.(serverName)
  }, [serverName, onActiveCheck])

  if (tableId == null) {
    return (
      <div className="order-empty">
        <p>Choose a table on the Tables tab, then Open order.</p>
        <button type="button" className="button" onClick={onBackToTables}>
          Go to Tables
        </button>
      </div>
    )
  }
  if (checks === null) return null
  if (!active) {
    return (
      <div className="order-empty">
        <p>This table has no open checks.</p>
        <button type="button" className="button" onClick={onBackToTables}>
          Back to Tables
        </button>
      </div>
    )
  }

  const locked = isPartlyPaid(active)
  const selectedItems = itemsOf(active).filter((item) => selected.has(item.orderItemId))

  function changeMode(next) {
    setSelected(new Set())
    setMode(next)
  }

  function switchCheck(id) {
    setActiveId(id)
    setSelected(new Set())
    setHighlightIds(new Set())
    setNotes(new Map())
    if (mode === 'select' || mode === 'locked') setMode('menu')
  }

  function toggleItem(item) {
    setSelected((current) => {
      const next = new Set(current)
      if (next.has(item.orderItemId)) next.delete(item.orderItemId)
      else next.add(item.orderItemId)
      return next
    })
  }

  /**
   * Runs one change and reloads. Returns the response, or null if it failed.
   * undoable: false for a change Undo can't reverse (Send), so its snackbar offers no Undo.
   */
  async function run(change, { undoable = true } = {}) {
    setBusy(true)
    try {
      const result = await change()
      if (result?.message) onResult(result.message, result.undo, undoable)
      return result
    } catch (error) {
      onError(error)
      return null
    } finally {
      setBusy(false)
      setReloads((count) => count + 1)
    }
  }

  async function moveCourse(courseId) {
    const ids = selectedItems.filter((item) => item.courseId !== courseId).map((item) => item.orderItemId)
    const result = await run(() => floorApi.moveCourse(active.checkId, ids, courseId))
    if (result) {
      setHighlightIds(new Set(ids))
      changeMode('menu')
    }
  }

  async function split() {
    const ids = selectedItems.map((item) => item.orderItemId)
    const result = await run(() => floorApi.split(active.checkId, ids))
    if (result) {
      setHighlightIds(new Set(ids))
      setPairId(result.checks[1].checkId)
      changeMode('split')
    }
  }

  function chooseTable() {
    onStartMove({
      fromTableId: tableId,
      fromTableNumber: active.tableNumber,
      fromCheckId: active.checkId,
      items: selectedItems.map((item) => ({
        orderItemId: item.orderItemId,
        name: item.name,
        lineTotalCents: item.lineTotalCents,
        courseName: `Course ${active.courses.find((course) => course.courseId === item.courseId)?.courseNumber} · ${item.courseName}`,
      })),
    })
  }

  async function pay(payment) {
    const label = active.checkLabel
    // Payments aren't undoable (api.md), so no snackbar offers Undo for them.
    const result = await run(() => floorApi.pay(active.checkId, payment), { undoable: false })
    if (!result) return
    // The change to hand back comes from the server, the source of truth.
    const change = result.payment?.changeDueCents > 0 ? ` · Change due ${formatCents(result.payment.changeDueCents)}` : ''
    if (result.checks[0]?.status === 'PAID') {
      onResult(
        `${label} paid · moved to today's paid checks${change}${result.warning ? `. ${result.warning.message}` : ''}`,
        result.undo,
        false,
      )
      changeMode('menu')
      setActiveId(others[0]?.checkId ?? null)
    } else if (change) {
      onResult(`${result.message}${change}`, result.undo, false)
    }
  }

  /** Adds the picked item, highlights it as "Just added", and reports whether it worked. */
  async function addItem(choice) {
    const before = new Set(itemsOf(active).map((item) => item.orderItemId))
    const result = await run(() => orderApi.addItem(active.checkId, choice))
    if (!result) return false
    const updated = result.checks.find((check) => check.checkId === active.checkId)
    const added = updated ? itemsOf(updated).filter((item) => !before.has(item.orderItemId)) : []
    setHighlightIds(new Set(added.map((item) => item.orderItemId)))
    setNotes(new Map(added.map((item) => [item.orderItemId, 'Just added'])))
    return true
  }

  async function removeItem(item) {
    await run(() => orderApi.removeItem(active.checkId, item.orderItemId))
  }

  /** Sends every held item; Send also goes back to Tables, Stay doesn't. */
  async function send(backToTables) {
    const result = await run(() => orderApi.send(active.checkId), { undoable: false })
    if (result && backToTables) onBackToTables()
  }

  const moreMenu = [
    { label: 'Select items', onClick: () => changeMode(locked ? 'locked' : 'select') },
    { label: 'Pay', onClick: () => changeMode('pay'), disabled: active.balanceCents === 0 },
  ]

  const badge = locked ? 'Partly paid' : checks.length > 1 ? active.checkLabel : '1 check'
  const heldCount = itemsOf(active).filter((item) => item.status === 'HELD').length
  const newCheck = onNewCheck ? () => onNewCheck(tableId, active.tableNumber) : undefined

  // ---------- split view (2.5): two checks side by side ----------
  if (mode === 'split' && pair) {
    return (
      <div className="order-screen order-screen-split">
        <CheckPanel check={active} checks={checks} badge={active.checkLabel} showCheckLine={false} highlightIds={new Set()}>
          <button type="button" className="button button-primary button-block" onClick={() => changeMode('pay')}>
            Pay
          </button>
        </CheckPanel>
        <CheckPanel
          check={pair}
          checks={checks}
          badge={`${pair.checkLabel} · new`}
          badgeTone="accent"
          showCheckLine={false}
          highlightIds={highlightIds}
        >
          <button
            type="button"
            className="button button-primary button-block"
            onClick={() => {
              setActiveId(pair.checkId)
              changeMode('pay')
            }}
          >
            Pay
          </button>
        </CheckPanel>
        <aside className="order-side">
          <ChecksOnTablePanel
            tableNumber={active.tableNumber}
            checks={checks}
            activeCheckId={pair.checkId}
            onPick={(id) => (id === active.checkId ? changeMode('menu') : setPairId(id))}
            onNewCheck={newCheck}
          />
        </aside>
      </div>
    )
  }

  // ---------- the usual layout: check on the left, panel on the right ----------
  let side
  if (mode === 'select') {
    side = (
      <SelectionPanel
        check={active}
        selectedItems={selectedItems}
        busy={busy}
        onMoveCourse={moveCourse}
        onChooseTable={chooseTable}
        onSplit={split}
        onClear={() => setSelected(new Set())}
      />
    )
  } else if (mode === 'locked') {
    side = <LockedPanel check={active} sentNote={RULE_TEXT.sentItem} />
  } else if (mode === 'pay') {
    side = (
      <PayPanel
        key={`${active.checkId}-${active.balanceCents}`}
        check={active}
        otherChecks={others}
        busy={busy}
        onPay={pay}
        onViewCheck={(id) => {
          setActiveId(id)
          setMode('pay')
        }}
      />
    )
  } else {
    side = <MenuPanel courses={active.courses} busy={busy} onAdd={addItem} onError={onError} />
  }

  let buttons
  if (mode === 'select') {
    buttons = (
      <button type="button" className="button button-block" onClick={() => changeMode('menu')}>
        Done selecting
      </button>
    )
  } else if (mode === 'menu') {
    // Adding and sending stay open on a part-paid check (section 6); only Pay changes.
    const sendReason = heldCount === 0 ? 'No held items to send' : undefined
    buttons = (
      <div className="order-buttons">
        <div className="button-trio">
          <button
            type="button"
            className="button"
            title="Keep new items held and go back to Tables"
            disabled={busy}
            onClick={onBackToTables}
          >
            Hold
          </button>
          <button
            type="button"
            className="button"
            title={sendReason ?? 'Send held items to the kitchen and stay on this check'}
            disabled={busy || heldCount === 0}
            onClick={() => send(false)}
          >
            Stay
          </button>
          <button
            type="button"
            className="button button-primary"
            title={sendReason ?? 'Send held items to the kitchen and go back to Tables'}
            disabled={busy || heldCount === 0}
            onClick={() => send(true)}
          >
            Send
          </button>
        </div>
        <button
          type="button"
          className="button button-primary button-block"
          disabled={busy || active.balanceCents === 0}
          onClick={() => changeMode('pay')}
        >
          {locked ? `Pay ${formatCents(active.balanceCents)}` : 'Pay'}
        </button>
      </div>
    )
  } else if (locked) {
    buttons = (
      <div className="button-pair">
        <button type="button" className="button button-block" onClick={() => changeMode('menu')}>
          Add items
        </button>
        <button type="button" className="button button-primary button-block" onClick={() => changeMode('pay')}>
          Pay {formatCents(active.balanceCents)}
        </button>
      </div>
    )
  } else {
    buttons = (
      <button
        type="button"
        className="button button-primary button-block"
        disabled={active.balanceCents === 0}
        onClick={() => changeMode(mode === 'pay' ? 'menu' : 'pay')}
      >
        {mode === 'pay' ? 'Back to order' : 'Pay'}
      </button>
    )
  }

  return (
    <div className="order-screen">
      <CheckPanel
        check={active}
        checks={checks}
        badge={badge}
        badgeTone={locked ? 'warning' : 'plain'}
        selecting={mode === 'select'}
        selectedIds={selected}
        highlightIds={highlightIds}
        notes={notes}
        busy={busy}
        menu={moreMenu}
        onToggleItem={toggleItem}
        onSwitchCheck={checks.length > 1 ? switchCheck : undefined}
        // Held items can be removed (1.4). Sent items, and every item on a part-paid
        // check (2.7), show the button disabled with the reason.
        onRemove={mode !== 'select' ? removeItem : undefined}
      >
        {buttons}
      </CheckPanel>
      <aside className="order-side" aria-label={mode === 'menu' ? 'Menu' : 'Actions'}>
        {side}
      </aside>
      {mode === 'select' && selectedItems.length > 0 && (
        <span className="visually-hidden" role="status">
          {plural(selectedItems.length, 'item')} selected
        </span>
      )}
    </div>
  )
}
