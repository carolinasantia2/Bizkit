import { useCallback, useEffect, useState } from 'react'
import TopBar from './components/TopBar.jsx'
import Snackbar from './components/Snackbar.jsx'
import EmptyTab from './components/EmptyTab.jsx'
import FloorPlan from './features/floor/FloorPlan.jsx'
import OrderScreen from './features/order/OrderScreen.jsx'
import ShiftScreen from './features/shift/ShiftScreen.jsx'
import NewCheckDialog from './features/order/NewCheckDialog.jsx'
import { orderApi } from './features/order/orderApi.js'
import { api } from './api/client.js'
import { getUndoState, postUndo, postUndoSkip } from './features/shift/shiftApi.js'

// The four tabs from the wireframes (Tables, Order, Checks, Shift). Checks is
// out of scope for this version, so it is shown disabled with the reason, like
// the other out-of-scope features (docs/api.md section 6).
const TABS = [
  { id: 'tables', label: 'Tables' },
  { id: 'order', label: 'Order' },
  {
    id: 'checks',
    label: 'Checks',
    disabledReason: 'All checks across tables: planned for a future version.',
  },
  {
    id: 'shift',
    label: 'Shift',
    description: 'Review paid and open checks, carry tabs over and see the report. Built in issue #19.',
  },
]

export default function App() {
  const [activeTab, setActiveTab] = useState(TABS[0].id)
  // The table and check open on the Order tab.
  const [order, setOrder] = useState({ tableId: null, checkId: null, highlight: null, key: 0 })
  // Items being moved to another table: the Tables tab shows its moving mode (2.2).
  const [moving, setMoving] = useState(null)
  const [serverName, setServerName] = useState(null)
  const [apiStatus, setApiStatus] = useState('checking')
  const [apiStatusDetail, setApiStatusDetail] = useState('')
  const [snackbar, setSnackbar] = useState(null)
  // The TopBar's Undo button. Loaded from GET /undo on mount; every ChangeResult
  // also returns a new UndoState, so screens pass it up via showResult or
  // onUndoStateChange.
  const [undo, setUndo] = useState(undefined)
  // Bumped after every undo so FloorPlan, OrderScreen and ShiftScreen re-fetch
  // their data with the checks the undo returned.
  const [floorRefreshKey, setFloorRefreshKey] = useState(0)
  // "New check" on a table: { tableId, tableNumber } while the dialog is open.
  const [newCheckFor, setNewCheckFor] = useState(null)
  const [openingCheck, setOpeningCheck] = useState(false)

  const dismissSnackbar = useCallback(() => setSnackbar(null), [])

  const refreshUndo = useCallback(() => {
    getUndoState().then(setUndo).catch(() => {})
  }, [])

  // A change that can be undone also offers Undo in its snackbar (wireframe 1.4).
  // Send and payments can't be undone, so their callers pass undoable = false.
  // The button's own state always comes from GET /undo, which knows when the
  // top entry is blocked.
  const showResult = useCallback((message, undoState, undoable = true) => {
    if (message) setSnackbar({ message, tone: 'info', undoable: undoable && Boolean(undoState?.canUndo) })
    refreshUndo()
  }, [refreshUndo])

  const showError = useCallback((error) => setSnackbar({ message: error.message, tone: 'error' }), [])

  // One request on load proves the frontend can reach the backend through CORS.
  useEffect(() => {
    let cancelled = false
    api
      .get('/health')
      .then((health) => {
        if (cancelled) return
        setApiStatus('online')
        setApiStatusDetail(`Database: ${health?.database ?? 'unknown'}`)
      })
      .catch((error) => {
        if (cancelled) return
        // status 0 means no response at all; anything else means the server answered.
        setApiStatus(error.status === 0 ? 'offline' : 'degraded')
        setApiStatusDetail(error.message)
        setSnackbar({ message: error.message, tone: 'error' })
      })
    return () => {
      cancelled = true
    }
  }, [])

  // Load the initial undo state so the button shows the right label even if
  // the page is refreshed mid-session. Floor/order actions update it via
  // showResult; undo actions update it directly below.
  useEffect(() => {
    getUndoState().then(setUndo).catch(() => {})
  }, [])

  // Undo: reverse the top stack entry, refresh all floor/shift screens with
  // the returned checks, and re-fetch undo state on any error (the entry may
  // have been discarded by the backend).
  const handleUndo = useCallback(async () => {
    try {
      const result = await postUndo()
      setSnackbar({ message: result.message, tone: 'info' })
      setFloorRefreshKey((k) => k + 1)
      refreshUndo()
    } catch (error) {
      setSnackbar({ message: error.message, tone: 'error' })
      refreshUndo()
    }
  }, [refreshUndo])

  // Skip: discard a blocked entry without reversing anything, then re-fetch
  // undo state on error so the button doesn't get stuck.
  const handleSkip = useCallback(async () => {
    try {
      await postUndoSkip()
      refreshUndo()
    } catch (error) {
      setSnackbar({ message: error.message, tone: 'error' })
      refreshUndo()
    }
  }, [refreshUndo])

  const openOrder = useCallback((tableId, checkId, highlight = null) => {
    setOrder((previous) => ({ tableId, checkId, highlight, key: previous.key + 1 }))
    setActiveTab('order')
  }, [])

  const startMove = useCallback((items) => {
    setMoving(items)
    setActiveTab('tables')
  }, [])

  const finishMove = useCallback(
    (result, targetTableId) => {
      const target = result.checks[result.checks.length - 1]
      const ids = moving?.items.map((item) => item.orderItemId) ?? []
      setMoving(null)
      showResult(result.message, result.undo)
      openOrder(targetTableId, target?.checkId ?? null, ids)
    },
    [moving, showResult, openOrder],
  )

  const cancelMove = useCallback(() => {
    const from = moving
    setMoving(null)
    if (from) openOrder(from.fromTableId, from.fromCheckId)
  }, [moving, openOrder])

  const startNewCheck = useCallback((tableId, tableNumber) => setNewCheckFor({ tableId, tableNumber }), [])

  async function openNewCheck(guestCount) {
    const { tableId } = newCheckFor
    setOpeningCheck(true)
    try {
      const result = await orderApi.openCheck(tableId, guestCount)
      setNewCheckFor(null)
      showResult(result.message, result.undo)
      openOrder(tableId, result.checks[0]?.checkId ?? null)
    } catch (error) {
      showError(error)
    } finally {
      setOpeningCheck(false)
    }
  }

  function changeTab(tabId) {
    if (moving && tabId !== 'tables') setMoving(null)
    setActiveTab(tabId)
  }

  const current = TABS.find((tab) => tab.id === activeTab)

  let screen
  if (current.id === 'tables') {
    screen = (
      <FloorPlan
        moving={moving}
        refreshKey={floorRefreshKey}
        onOpenOrder={openOrder}
        onMoved={finishMove}
        onCancelMove={cancelMove}
        onNewCheck={startNewCheck}
        onError={showError}
      />
    )
  } else if (current.id === 'order') {
    screen = (
      <OrderScreen
        key={order.key}
        tableId={order.tableId}
        checkId={order.checkId}
        highlight={order.highlight}
        refreshKey={floorRefreshKey}
        onActiveCheck={setServerName}
        onStartMove={startMove}
        onResult={showResult}
        onError={showError}
        onBackToTables={() => setActiveTab('tables')}
        onNewCheck={startNewCheck}
      />
    )
  } else if (current.id === 'shift') {
    screen = (
      <ShiftScreen
        refreshKey={floorRefreshKey}
        onUndoStateChange={refreshUndo}
        setSnackbar={setSnackbar}
        onTabChange={changeTab}
      />
    )
  } else {
    screen = <EmptyTab title={current.label} description={current.description} />
  }

  return (
    <div className="app">
      <TopBar
        tabs={TABS}
        activeTab={activeTab}
        onTabChange={changeTab}
        apiStatus={apiStatus}
        apiStatusDetail={apiStatusDetail}
        undo={undo}
        onUndo={handleUndo}
        onSkip={handleSkip}
        serverName={activeTab === 'order' ? serverName : null}
      />

      <main className="app-main" role="tabpanel" id={`panel-${current.id}`} aria-labelledby={`tab-${current.id}`}>
        {screen}
      </main>

      <Snackbar
        message={snackbar?.message}
        tone={snackbar?.tone}
        actionLabel={snackbar?.undoable ? 'Undo' : undefined}
        onAction={() => {
          setSnackbar(null)
          handleUndo()
        }}
        onDismiss={dismissSnackbar}
        duration={snackbar?.tone === 'error' ? null : 4000}
      />

      {newCheckFor && (
        <NewCheckDialog
          tableNumber={newCheckFor.tableNumber}
          busy={openingCheck}
          onConfirm={openNewCheck}
          onCancel={() => setNewCheckFor(null)}
        />
      )}
    </div>
  )
}