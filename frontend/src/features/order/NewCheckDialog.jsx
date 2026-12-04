import { useState } from 'react'
import Dialog from '../../components/Dialog.jsx'
import { SIGNED_IN_SERVER } from './orderApi.js'

/**
 * "New check" on the Tables tab or the Order screen: asks how many guests,
 * then POST /checks opens an empty check for the signed-in server.
 */
export default function NewCheckDialog({ tableNumber, busy, onConfirm, onCancel }) {
  const [guests, setGuests] = useState(2)

  return (
    <Dialog
      open
      title={`New check on Table ${tableNumber}`}
      onClose={onCancel}
      actions={[
        { label: 'Cancel', onClick: onCancel, disabled: busy },
        { label: 'Open check', variant: 'primary', onClick: () => onConfirm(guests), disabled: busy },
      ]}
    >
      <p>Server {SIGNED_IN_SERVER.name}. How many guests?</p>
      <div className="guest-stepper">
        <button
          type="button"
          className="button"
          aria-label="One guest fewer"
          disabled={guests <= 1}
          onClick={() => setGuests((count) => count - 1)}
        >
          −
        </button>
        <output aria-live="polite" aria-label="Guests">
          {guests}
        </output>
        <button
          type="button"
          className="button"
          aria-label="One guest more"
          disabled={guests >= 20}
          onClick={() => setGuests((count) => count + 1)}
        >
          +
        </button>
      </div>
    </Dialog>
  )
}
