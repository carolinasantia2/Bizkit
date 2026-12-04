import { useCallback, useEffect, useState } from 'react'
import TopBar from './components/TopBar.jsx'
import Snackbar from './components/Snackbar.jsx'
import EmptyTab from './components/EmptyTab.jsx'
import FloorPlan from './features/floor/FloorPlan.jsx'
import OrderScreen from './features/order/OrderScreen.jsx'
import { api } from './api/client.js'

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
  // The TopBar's Undo button. Every change returns the new UndoState, so screens
  // pass it up here. Pressing Undo is wired in #19.
  const [undo, setUndo] = useState(undefined)

  const dismissSnackbar = useCallback(() => setSnackbar(null), [])

  const showResult = useCallback((message, undoState) => {
    if (message) setSnackbar({ message, tone: 'info' })
    if (undoState) setUndo(undoState)
  }, [])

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
        onOpenOrder={openOrder}
        onMoved={finishMove}
        onCancelMove={cancelMove}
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
        onActiveCheck={setServerName}
        onStartMove={startMove}
        onResult={showResult}
        onError={showError}
        onBackToTables={() => setActiveTab('tables')}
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
        serverName={activeTab === 'order' ? serverName : null}
      />

      <main className="app-main" role="tabpanel" id={`panel-${current.id}`} aria-labelledby={`tab-${current.id}`}>
        {screen}
      </main>

      <Snackbar
        message={snackbar?.message}
        tone={snackbar?.tone}
        onDismiss={dismissSnackbar}
        duration={snackbar?.tone === 'error' ? null : 4000}
      />
    </div>
  )
}
