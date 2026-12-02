import { useRef } from 'react'

const NO_UNDO = { canUndo: false, label: null, blocked: false, blockedReason: null }

const STATUS_TEXT = {
  checking: 'Connecting…',
  online: 'Connected',
  degraded: 'Database offline',
  offline: 'Server offline',
}

/**
 * The bar across every screen: app name, the tabs, server status, Undo and the
 * server shown on the open check ("Server: Maya R.", wireframes 1.1 to 3.3).
 * Undo is a placeholder until the Close Shift task wires it to /undo; it already
 * takes the shared UndoState shape so that wiring only passes props.
 */
export default function TopBar({
  tabs,
  activeTab,
  onTabChange,
  apiStatus = 'checking',
  apiStatusDetail,
  undo = NO_UNDO,
  onUndo,
  onSkip,
  serverName,
}) {
  const tabRefs = useRef([])

  function handleTabKeyDown(event, index) {
    let next = null
    if (event.key === 'ArrowRight') next = (index + 1) % tabs.length
    if (event.key === 'ArrowLeft') next = (index - 1 + tabs.length) % tabs.length
    if (event.key === 'Home') next = 0
    if (event.key === 'End') next = tabs.length - 1
    if (next === null) return
    event.preventDefault()
    onTabChange(tabs[next].id)
    tabRefs.current[next]?.focus()
  }

  const undoText = undo.label ? `Undo: ${undo.label}` : 'Undo'
  const undoTitle = undo.blocked ? undo.blockedReason : undo.label ? `Undo "${undo.label}"` : 'Nothing to undo'

  return (
    <header className="topbar">
      <span className="topbar-brand">Bizkit POS</span>

      <nav className="topbar-tabs" role="tablist" aria-label="Screens">
        {tabs.map((tab, index) => {
          const selected = tab.id === activeTab
          return (
            <button
              key={tab.id}
              ref={(element) => {
                tabRefs.current[index] = element
              }}
              type="button"
              role="tab"
              id={`tab-${tab.id}`}
              aria-selected={selected}
              aria-controls={`panel-${tab.id}`}
              tabIndex={selected ? 0 : -1}
              className="topbar-tab"
              onClick={() => onTabChange(tab.id)}
              onKeyDown={(event) => handleTabKeyDown(event, index)}
            >
              {tab.label}
            </button>
          )
        })}
      </nav>

      <div className="topbar-end">
        <span className="api-status" data-status={apiStatus} title={apiStatusDetail}>
          <span>{STATUS_TEXT[apiStatus]}</span>
        </span>

        <div className="undo">
          <button
            type="button"
            className="undo-button"
            disabled={!undo.canUndo || !onUndo}
            title={undoTitle}
            onClick={onUndo}
          >
            {undo.blocked ? undo.blockedReason : undoText}
          </button>
          {undo.blocked && onSkip && (
            <button type="button" className="undo-skip" onClick={onSkip}>
              Skip
            </button>
          )}
        </div>

        {serverName && <span className="topbar-server">Server: {serverName}</span>}
      </div>
    </header>
  )
}
