import { useEffect, useState } from 'react'
import CheckPanel from '../floor/CheckPanel.jsx'
import PayPanel from '../floor/PayPanel.jsx'
import { ChecksOnTablePanel, LockedPanel, MenuPlaceholder, SelectionPanel } from '../floor/ActionPanels.jsx'
import { RULE_TEXT, floorApi, formatCents, isPartlyPaid, itemsOf, plural } from '../floor/floorApi.js'

/**
 * The Order tab: the check on the left, and a right side that changes with
 * what the server is doing (wireframes 1.2 to 1.4 and 2.1 to 2.7):
 *
 *   menu    the menu browser (Carolina, #17); MenuPlaceholder until then
 *   select  "2 items selected": move to a course or table, or split (2.1)
 *   locked  "Change items", disabled because the check has a payment (2.7)
 *   pay     "Pay Check 1" with the open-checks warning (2.6)
 *   split   the original and the new check side by side, plus the table's checks (2.5)
 *
 * This frame and the floor panels are Tolu's (#18); the menu panel plugs into
 * the right side in "menu" mode.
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
}) {
  const [checks, setChecks] = useState(null)
  const [activeId, setActiveId] = useState(checkId)
  const [mode, setMode] = useState('menu')
  const [selected, setSelected] = useState(new Set())
  const [pairId, setPairId] = useState(null)
  const [highlightIds, setHighlightIds] = useState(highlight ? new Set(highlight) : new Set())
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

  /** Runs one change and reloads. Returns the response, or null if it failed. */
  async function run(change) {
    setBusy(true)
    try {
      const result = await change()
      if (result?.message) onResult(result.message, result.undo)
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
    const result = await run(() => floorApi.pay(active.checkId, payment))
    if (!result) return
    // The change to hand back comes from the server, the source of truth.
    const change = result.payment?.changeDueCents > 0 ? ` · Change due ${formatCents(result.payment.changeDueCents)}` : ''
    if (result.checks[0]?.status === 'PAID') {
      onResult(
        `${label} paid · moved to today's paid checks${change}${result.warning ? `. ${result.warning.message}` : ''}`,
        result.undo,
      )
      changeMode('menu')
      setActiveId(others[0]?.checkId ?? null)
    } else if (change) {
      onResult(`${result.message}${change}`, result.undo)
    }
  }

  async function removeItem(item) {
    await run(() => floorApi.removeItem(active.checkId, item.orderItemId))
  }

  const moreMenu = [
    { label: 'Select items', onClick: () => changeMode(locked ? 'locked' : 'select') },
    { label: 'Pay', onClick: () => changeMode('pay'), disabled: active.balanceCents === 0 },
  ]

  const badge = locked ? 'Partly paid' : checks.length > 1 ? active.checkLabel : '1 check'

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
    side = <MenuPlaceholder />
  }

  let buttons
  if (mode === 'select') {
    buttons = (
      <button type="button" className="button button-block" onClick={() => changeMode('menu')}>
        Done selecting
      </button>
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
        busy={busy}
        menu={moreMenu}
        onToggleItem={toggleItem}
        onSwitchCheck={checks.length > 1 ? switchCheck : undefined}
        // Wireframe 2.7 shows the remove buttons disabled on a locked check. Removing
        // held items on a normal check is part of the order screen (1.4, #17).
        onRemove={locked && mode !== 'select' ? removeItem : undefined}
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
