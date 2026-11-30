import { useEffect, useState } from 'react'
import './floor.css'
import ChooseCheckDialog from './ChooseCheckDialog.jsx'
import { floorApi, formatCents, itemsOf, plural } from './floorApi.js'

/**
 * The Tables tab. Wireframe 1.1 is the floor plan: tap a table, then Open
 * order. Wireframes 2.2 and 2.4 are the same plan in "moving" mode: the
 * server is moving items from a check and taps the table they belong to. Each
 * tile says what will happen there (the auto-merge rules), and a table with
 * several checks asks which one.
 *
 * moving: null, or { fromTableId, fromTableNumber, items: [{ orderItemId, name, lineTotalCents, courseName }] }
 */
export default function FloorPlan({ moving, refreshKey = 0, onOpenOrder, onMoved, onCancelMove, onNewCheck, onError }) {
  const [tables, setTables] = useState([])
  const [area, setArea] = useState(null)
  const [selectedTableId, setSelectedTableId] = useState(null)
  const [checks, setChecks] = useState([])
  const [selectedCheckId, setSelectedCheckId] = useState(null)
  const [busy, setBusy] = useState(false)
  const [pendingChoice, setPendingChoice] = useState(null)

  useEffect(() => {
    let cancelled = false
    floorApi
      .getTables()
      .then((all) => {
        if (!cancelled) setTables(all)
      })
      .catch((error) => {
        if (!cancelled) onError(error)
      })
    return () => {
      cancelled = true
    }
  }, [refreshKey, onError])

  // The selected table's checks, for the side panel (1.1).
  useEffect(() => {
    if (selectedTableId == null || moving) return undefined
    let cancelled = false
    floorApi
      .getChecks(selectedTableId)
      .then((list) => {
        if (cancelled) return
        setChecks(list)
        setSelectedCheckId(list[0]?.checkId ?? null)
      })
      .catch((error) => {
        if (!cancelled) onError(error)
      })
    return () => {
      cancelled = true
    }
  }, [selectedTableId, moving, refreshKey, onError])

  const areas = []
  for (const table of tables) {
    if (!areas.includes(table.areaName)) areas.push(table.areaName)
  }
  const currentArea = area ?? (moving ? tables.find((t) => t.tableId === moving.fromTableId)?.areaName : null) ?? areas[0]
  const shown = tables.filter((table) => table.areaName === currentArea)
  const selectedTable = tables.find((table) => table.tableId === selectedTableId)
  const target = moving && selectedTable && selectedTable.tableId !== moving.fromTableId ? selectedTable : null

  function tapTable(table) {
    if (moving && table.tableId === moving.fromTableId) return
    setSelectedTableId(table.tableId)
  }

  async function move(targetCheckId = null) {
    if (!target) return
    const ids = moving.items.map((item) => item.orderItemId)
    setBusy(true)
    try {
      const result = await floorApi.moveTable(ids, target.tableId, targetCheckId)
      if (result.result === 'CHOOSE_CHECK') {
        setPendingChoice({ orderItemIds: ids, options: result.options, key: `${target.tableId}:${ids.join(",")}` })
        return
      }
      setPendingChoice(null)
      onMoved(result, target.tableId)
    } catch (error) {
      onError(error)
    } finally {
      setBusy(false)
    }
  }

  function tileHint(table) {
    if (!moving) return null
    if (table.tableId === moving.fromTableId) return { text: 'Moving from here', tone: 'plain' }
    if (table.openCheckCount === 1) return { text: 'Will merge into its check', tone: target?.tableId === table.tableId ? 'accent' : 'plain' }
    if (table.openCheckCount > 1) return { text: 'Will ask which check', tone: target?.tableId === table.tableId ? 'accent' : 'plain' }
    return null
  }

  const courses = []
  for (const item of moving?.items ?? []) {
    if (!courses.includes(item.courseName)) courses.push(item.courseName)
  }

  return (
    <div className={moving && pendingChoice ? 'floor-screen floor-screen-dimmed' : 'floor-screen'}>
      <section className="floor-main">
        <div className="floor-head">
          <h1 className="screen-title">{currentArea}</h1>
          <div className="segmented" role="group" aria-label="Area">
            {areas.map((name) => (
              <button
                key={name}
                type="button"
                className="segment"
                aria-pressed={name === currentArea}
                onClick={() => setArea(name)}
              >
                {name}
              </button>
            ))}
          </div>
        </div>

        {moving && (
          <p className="moving-banner" role="status">
            Moving {plural(moving.items.length, 'item')} from Table {moving.fromTableNumber}. Tap the table{' '}
            {moving.items.length === 1 ? 'it belongs' : 'they belong'} to.
          </p>
        )}

        <div className="table-grid">
          {shown.map((table) => {
            const hint = tileHint(table)
            const isSource = moving && table.tableId === moving.fromTableId
            const state = isSource ? 'source' : target?.tableId === table.tableId ? 'target' : !moving && table.tableId === selectedTableId ? 'selected' : null
            return (
              <button
                key={table.tableId}
                type="button"
                className="table-tile"
                data-state={state ?? undefined}
                data-empty={table.openCheckCount === 0}
                aria-pressed={state === 'selected' || state === 'target'}
                disabled={Boolean(isSource)}
                onClick={() => tapTable(table)}
              >
                <span className="table-tile-number">Table {table.tableNumber}</span>
                <span className="table-tile-status">
                  {table.openCheckCount === 0
                    ? 'Empty'
                    : `${plural(table.openCheckCount, 'open check')} · ${formatCents(table.openTotalCents)}`}
                </span>
                {hint && <span className={`table-tile-hint table-tile-hint-${hint.tone}`}>{hint.text}</span>}
              </button>
            )
          })}
        </div>
      </section>

      {moving ? (
        <aside className="side-panel">
          <h2 className="panel-title">Moving {plural(moving.items.length, 'item')}</h2>
          <p className="panel-subtitle">
            From Table {moving.fromTableNumber} · {courses.join(', ')}
          </p>
          <ul className="moving-list">
            {moving.items.map((item) => (
              <li key={item.orderItemId} className="moving-item">
                <span>{item.name}</span>
                <span>{formatCents(item.lineTotalCents)}</span>
              </li>
            ))}
          </ul>
          <div className="panel-actions">
            <button type="button" className="button button-primary button-block" disabled={!target || busy} onClick={() => move()}>
              {target ? `Move to Table ${target.tableNumber}` : 'Tap a table'}
            </button>
            <button type="button" className="button button-block" disabled={busy} onClick={onCancelMove}>
              Cancel
            </button>
          </div>
        </aside>
      ) : (
        <aside className="side-panel">
          {selectedTable ? (
            <>
              <h2 className="panel-title">Table {selectedTable.tableNumber}</h2>
              <p className="panel-subtitle">
                {selectedTable.openCheckCount === 0
                  ? 'No open checks'
                  : `${plural(selectedTable.openCheckCount, 'open check')} · ${plural(
                      checks.reduce((sum, check) => sum + check.guestCount, 0),
                      'guest',
                    )}`}
              </p>
              <div className="check-cards">
                {checks.map((check) => (
                  <button
                    key={check.checkId}
                    type="button"
                    className="check-card"
                    aria-pressed={check.checkId === selectedCheckId}
                    onClick={() => setSelectedCheckId(check.checkId)}
                  >
                    <span>{check.checkLabel}</span>
                    <span className="check-card-detail">
                      {plural(itemsOf(check).length, 'item')} · {formatCents(check.totalCents)}
                    </span>
                  </button>
                ))}
              </div>
              <div className="panel-actions">
                <button
                  type="button"
                  className="button button-primary button-block"
                  disabled={selectedCheckId == null}
                  onClick={() => onOpenOrder(selectedTable.tableId, selectedCheckId)}
                >
                  Open order
                </button>
                <button
                  type="button"
                  className="button button-block"
                  disabled={!onNewCheck}
                  title={onNewCheck ? undefined : 'Opening a check comes with the order endpoints (#14).'}
                  onClick={() => onNewCheck?.(selectedTable.tableId)}
                >
                  New check
                </button>
              </div>
            </>
          ) : (
            <p className="panel-empty">Tap a table to see its checks.</p>
          )}
        </aside>
      )}

      <ChooseCheckDialog
        key={pendingChoice?.key ?? 'none'}
        pending={pendingChoice}
        busy={busy}
        onCancel={() => setPendingChoice(null)}
        onConfirm={(checkId) => move(checkId)}
      />
    </div>
  )
}
