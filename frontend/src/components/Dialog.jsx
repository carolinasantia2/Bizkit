import { useEffect, useRef } from 'react'

/**
 * A modal dialog built on the native <dialog> element, which handles focus
 * trapping, the backdrop and the Escape key. Used for "Table 5 has 2 open
 * checks" and "5 tabs are still open".
 *
 * actions: [{ label, onClick, variant: 'primary' | 'secondary', disabled }]
 */
export default function Dialog({ open, title, children, actions = [], onClose }) {
  const dialogRef = useRef(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  function handleCancel(event) {
    // Escape: let React state decide whether the dialog closes.
    event.preventDefault()
    onClose?.()
  }

  return (
    <dialog ref={dialogRef} className="dialog" aria-labelledby="dialog-title" onCancel={handleCancel}>
      <div className="dialog-body">
        <h2 id="dialog-title" className="dialog-title">
          {title}
        </h2>
        <div className="dialog-content">{children}</div>
      </div>
      {actions.length > 0 && (
        <div className="dialog-actions">
          {actions.map((action) => (
            <button
              key={action.label}
              type="button"
              className={action.variant === 'primary' ? 'button button-primary' : 'button'}
              disabled={action.disabled}
              onClick={action.onClick}
            >
              {action.label}
            </button>
          ))}
        </div>
      )}
    </dialog>
  )
}
