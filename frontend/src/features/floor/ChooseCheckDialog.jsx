import { useState } from 'react'
import Dialog from '../../components/Dialog.jsx'
import { formatCents, itemsOf, plural } from './floorApi.js'

const NEW_CHECK = -1

/**
 * Wireframe 2.4: shown only when the destination table already has more than
 * one check. The first check is preselected, so the common case is still one
 * tap; "A new separate check" sends targetCheckId -1. Nothing has moved until
 * the server confirms.
 */
export default function ChooseCheckDialog({ pending, busy, onConfirm, onCancel }) {
  const [choice, setChoice] = useState(pending?.options[0]?.checkId ?? NEW_CHECK)

  if (!pending) return null
  const one = pending.orderItemIds.length === 1
  const tableNumber = pending.options[0]?.tableNumber

  return (
    <Dialog
      open
      title={`Table ${tableNumber} has ${pending.options.length} open checks`}
      onClose={onCancel}
      actions={[
        { label: 'Cancel', onClick: onCancel, disabled: busy },
        { label: one ? 'Move item' : 'Move items', variant: 'primary', onClick: () => onConfirm(choice), disabled: busy },
      ]}
    >
      <p>Where should the selected {one ? 'item' : 'items'} go?</p>
      <div className="choice-list" role="radiogroup" aria-label="Check to move to">
        {pending.options.map((option) => (
          <label key={option.checkId} className="choice">
            <input
              type="radio"
              name="targetCheck"
              checked={choice === option.checkId}
              onChange={() => setChoice(option.checkId)}
            />
            <span className="choice-text">
              <span>{option.checkLabel}</span>
              <span className="choice-detail">
                {plural(itemsOf(option).length, 'item')} · {formatCents(option.totalCents)}
              </span>
            </span>
          </label>
        ))}
        <label className="choice">
          <input type="radio" name="targetCheck" checked={choice === NEW_CHECK} onChange={() => setChoice(NEW_CHECK)} />
          <span className="choice-text">
            <span>A new separate check</span>
            <span className="choice-detail">Guest pays on their own</span>
          </span>
        </label>
      </div>
    </Dialog>
  )
}
