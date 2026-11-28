import { useEffect } from 'react'

/**
 * A short message at the bottom of the screen, such as "Merged 2 items into
 * Table 4's check". Hides itself after `duration` ms; pass duration={null} to
 * keep it until dismissed. An optional action button sits next to the text.
 */
export default function Snackbar({ message, tone = 'info', actionLabel, onAction, onDismiss, duration = 4000 }) {
  useEffect(() => {
    if (!message || duration === null) return undefined
    const timer = setTimeout(onDismiss, duration)
    return () => clearTimeout(timer)
  }, [message, duration, onDismiss])

  if (!message) return null

  return (
    <div className="snackbar" data-tone={tone} role={tone === 'error' ? 'alert' : 'status'} aria-live="polite">
      <span className="snackbar-message">{message}</span>
      {actionLabel && onAction && (
        <button type="button" className="snackbar-action" onClick={onAction}>
          {actionLabel}
        </button>
      )}
      <button type="button" className="snackbar-close" aria-label="Dismiss" onClick={onDismiss}>
        ×
      </button>
    </div>
  )
}
