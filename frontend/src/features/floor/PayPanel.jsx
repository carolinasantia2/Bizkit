import { useState } from 'react'
import { formatCents } from './floorApi.js'

/** Parses "12.50" or "12" into cents, or returns null if it isn't a valid amount. */
function toCents(text) {
  const trimmed = text.trim()
  if (!/^\d+(\.\d{1,2})?$/.test(trimmed)) return null
  const [dollars, fraction = ''] = trimmed.split('.')
  return Number(dollars) * 100 + Number(fraction.padEnd(2, '0'))
}

const METHODS = [
  { id: 'CARD', label: 'Card' },
  { id: 'CASH', label: 'Cash' },
  { id: 'OTHER', label: 'Other' },
]

/**
 * Wireframe 2.6: pay one check. The amount can be up to what is due; higher
 * amounts are refused before anything is sent. When other checks on the same
 * table are still open, a warning says how much is left, so nothing walks out
 * unpaid.
 *
 * otherChecks: the table's other open checks (from the server)
 */
export default function PayPanel({ check, otherChecks, busy, onPay, onViewCheck }) {
  const [method, setMethod] = useState('CARD')
  const [amount, setAmount] = useState((check.balanceCents / 100).toFixed(2))
  const [tip, setTip] = useState('0.00')
  const [cardLastFour, setCardLastFour] = useState('')
  const [authCode, setAuthCode] = useState('')
  const [tendered, setTendered] = useState('')

  const amountCents = toCents(amount)
  const tipCents = toCents(tip)
  const tenderedCents = toCents(tendered)

  let problem = null
  if (amountCents === null || amountCents <= 0) problem = 'Enter an amount.'
  else if (amountCents > check.balanceCents) problem = `Amount can be up to ${formatCents(check.balanceCents)} due.`
  else if (tipCents === null) problem = 'Enter a tip, or 0.'
  else if (method === 'CARD' && !/^\d{4}$/.test(cardLastFour)) problem = 'Enter the last four digits of the card.'
  else if (method === 'CARD' && authCode.trim() === '') problem = 'Enter the authorization code.'
  else if (method === 'CASH' && (tenderedCents === null || tenderedCents < amountCents + tipCents))
    problem = 'Cash handed over must cover the amount plus tip.'
  const changeDue = method === 'CASH' && !problem ? tenderedCents - amountCents - tipCents : null

  const unpaid = otherChecks.filter((other) => other.balanceCents > 0)

  function submit(event) {
    event.preventDefault()
    if (problem) return
    onPay({
      paymentType: method,
      amountCents,
      tipCents,
      cardLastFour: method === 'CARD' ? cardLastFour : null,
      authCode: method === 'CARD' ? authCode.trim() : null,
      amountTenderedCents: method === 'CASH' ? tenderedCents : null,
    })
  }

  return (
    <form className="action-panel pay-panel" onSubmit={submit} aria-label={`Pay ${check.checkLabel}`}>
      <h2 className="panel-title panel-title-regular">Pay {check.checkLabel}</h2>
      <p className="pay-amount">{formatCents(check.balanceCents)}</p>
      <p className="pay-summary">
        Total {formatCents(check.totalCents)} · Paid {formatCents(check.paidCents)} · Due {formatCents(check.balanceCents)}
      </p>
      <p className="field-help">Amount can be up to {formatCents(check.balanceCents)} due; higher amounts are disabled</p>

      {unpaid.length > 0 && (
        <div className="notice notice-warning">
          <strong>
            Table {check.tableNumber} still has {unpaid.length} other open check{unpaid.length === 1 ? '' : 's'}
          </strong>
          <span>
            {unpaid.map((other) => `${other.checkLabel} · ${formatCents(other.balanceCents)}`).join(', ')}{' '}
            {unpaid.length === 1 ? 'is' : 'are'} unpaid. Collect {unpaid.length === 1 ? 'it' : 'them'} before the guests
            leave.
          </span>
        </div>
      )}

      <h3 className="section-label">Payment method</h3>
      <div className="option-row option-row-fill" role="radiogroup" aria-label="Payment method">
        {METHODS.map((option) => (
          <button
            key={option.id}
            type="button"
            role="radio"
            aria-checked={method === option.id}
            className="option-button"
            data-chosen={method === option.id}
            onClick={() => setMethod(option.id)}
          >
            {option.label}
          </button>
        ))}
      </div>

      <div className="pay-fields">
        <label className="field">
          <span>Amount</span>
          <input inputMode="decimal" value={amount} onChange={(event) => setAmount(event.target.value)} />
        </label>
        <label className="field">
          <span>Tip</span>
          <input inputMode="decimal" value={tip} onChange={(event) => setTip(event.target.value)} />
        </label>
        {method === 'CARD' && (
          <>
            <label className="field">
              <span>Card last four</span>
              <input
                inputMode="numeric"
                maxLength={4}
                value={cardLastFour}
                onChange={(event) => setCardLastFour(event.target.value.replace(/\D/g, ''))}
              />
            </label>
            <label className="field">
              <span>Auth code</span>
              <input maxLength={12} value={authCode} onChange={(event) => setAuthCode(event.target.value)} />
            </label>
          </>
        )}
        {method === 'CASH' && (
          <label className="field">
            <span>Cash handed over</span>
            <input inputMode="decimal" value={tendered} onChange={(event) => setTendered(event.target.value)} />
            {changeDue !== null && <span className="field-help">Change due {formatCents(changeDue)}</span>}
          </label>
        )}
      </div>

      <div className="panel-footer panel-footer-split">
        {problem && <p className="field-help field-help-problem">{problem}</p>}
        <div className="button-pair">
          {unpaid.length > 0 ? (
            <button type="button" className="button button-block" onClick={() => onViewCheck(unpaid[0].checkId)}>
              View {unpaid[0].checkLabel}
            </button>
          ) : (
            <span />
          )}
          <button type="submit" className="button button-primary button-block" disabled={busy || Boolean(problem)}>
            Pay this check
          </button>
        </div>
      </div>
    </form>
  )
}
