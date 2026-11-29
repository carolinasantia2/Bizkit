import { useCallback, useEffect, useState } from 'react'
import TopBar from './components/TopBar.jsx'
import Snackbar from './components/Snackbar.jsx'
import EmptyTab from './components/EmptyTab.jsx'
import { api } from './api/client.js'

const TABS = [
  {
    id: 'order',
    label: 'Take Order',
    description: 'Pick a table, browse the menu and build the order. Built in issue #17.',
  },
  {
    id: 'tables',
    label: 'Tables',
    description: 'Move, merge, split and pay checks on the floor. Built in issue #18.',
  },
  {
    id: 'shift',
    label: 'Close Shift',
    description: 'Review paid and open checks, carry tabs over and see the report. Built in issue #19.',
  },
]

export default function App() {
  const [activeTab, setActiveTab] = useState(TABS[0].id)
  const [apiStatus, setApiStatus] = useState('checking')
  const [apiStatusDetail, setApiStatusDetail] = useState('')
  const [snackbar, setSnackbar] = useState(null)

  const dismissSnackbar = useCallback(() => setSnackbar(null), [])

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

  const current = TABS.find((tab) => tab.id === activeTab)

  return (
    <div className="app">
      <TopBar
        tabs={TABS}
        activeTab={activeTab}
        onTabChange={setActiveTab}
        apiStatus={apiStatus}
        apiStatusDetail={apiStatusDetail}
      />

      <main className="app-main" role="tabpanel" id={`panel-${current.id}`} aria-labelledby={`tab-${current.id}`}>
        <EmptyTab title={current.label} description={current.description} />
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
