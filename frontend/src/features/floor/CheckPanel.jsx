import { useState } from 'react'
import { RULE_TEXT, formatCents, isPartlyPaid, plural } from './floorApi.js'

/**
 * The check on the left of the Order screen (wireframes 1.2, 2.1, 2.3, 2.5,
 * 2.6, 2.7). It shows one check's courses and items, and in selection mode a
 * checkbox on each item. Everything shown comes from the server; this panel
 * calculates nothing.
 *
 * badge:        text for the pill next to the table name, or null
 * checks:       every open check on the table, for the switcher pills (2.6)
 * selecting:    show checkboxes (2.1)
 * highlightIds: items to highlight, e.g. just merged or split (2.3, 2.5)
 * notes:        Map of orderItemId to a short label, e.g. "Just added" (1.4)
 * menu:         [{ label, onClick, disabled }] for the "more" button
 * onRemove:     (item) => void; shows the remove button on each item
 * children:     the buttons at the bottom of the panel
 */
export default function CheckPanel({
  check,
  checks = [],
  badge = null,
  badgeTone = 'plain',
  showCheckLine = true,
  selecting = false,
  selectedIds = new Set(),
  highlightIds = new Set(),
  notes = new Map(),
  busy = false,
  menu = [],
  onToggleItem,
  onSwitchCheck,
  onRemove,
  children,
}) {
  const [menuOpen, setMenuOpen] = useState(false)
  const locked = isPartlyPaid(check)
  const position = checks.findIndex((candidate) => candidate.checkId === check.checkId) + 1

  return (
    <section className="check-panel" aria-label={`Table ${check.tableNumber}, ${check.checkLabel}`}>
      <header className="check-head">
        <h1 className="screen-title">Table {check.tableNumber}</h1>
        <div className="check-head-end">
          {badge && <span className={`badge badge-${badgeTone}`}>{badge}</span>}
          {menu.length > 0 && (
            <div className="more">
              <button
                type="button"
                className="more-button"
                aria-label="More actions"
                aria-expanded={menuOpen}
                onClick={() => setMenuOpen((open) => !open)}
              >
                ⋮
              </button>
              {menuOpen && (
                <ul className="more-menu" role="menu">
                  {menu.map((entry) => (
                    <li key={entry.label}>
                      <button
                        type="button"
                        role="menuitem"
                        disabled={entry.disabled}
                        onClick={() => {
                          setMenuOpen(false)
                          entry.onClick()
                        }}
                      >
                        {entry.label}
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
        </div>
      </header>

      <p className="check-line">
        {showCheckLine && position > 0 && `Check ${position} of ${checks.length} · `}
        {plural(check.guestCount, 'guest')} · Server {check.serverName}
      </p>

      {checks.length > 1 && onSwitchCheck && (
        <div className="check-pills" role="group" aria-label="Checks on this table">
          {checks.map((candidate) => (
            <button
              key={candidate.checkId}
              type="button"
              className="pill"
              aria-pressed={candidate.checkId === check.checkId}
              onClick={() => onSwitchCheck(candidate.checkId)}
            >
              {candidate.checkLabel} · {formatCents(candidate.totalCents)}
            </button>
          ))}
        </div>
      )}

      {locked && (
        <dl className="money-box">
          <div>
            <dt>Total</dt>
            <dd>{formatCents(check.totalCents)}</dd>
          </div>
          <div>
            <dt>Paid</dt>
            <dd>{formatCents(check.paidCents)}</dd>
          </div>
          <div>
            <dt>Due</dt>
            <dd>{formatCents(check.balanceCents)}</dd>
          </div>
        </dl>
      )}

      <div className="courses">
        {check.courses.map((course) => (
          <section key={course.courseId} className="course">
            <h2 className="course-name">
              Course {course.courseNumber} · {course.courseName}
            </h2>
            {course.items.length === 0 ? (
              <p className="course-empty">No items</p>
            ) : (
              <ul className="item-list">
                {course.items.map((item) => {
                  const selected = selectedIds.has(item.orderItemId)
                  const highlighted = highlightIds.has(item.orderItemId)
                  const removeBlock = locked ? RULE_TEXT.partlyPaid : item.status === 'SENT' ? RULE_TEXT.sentItem : null
                  const body = (
                    <>
                      <span className="item-main">
                        <span className="item-name">
                          {item.quantity > 1 && `${item.quantity} × `}
                          {item.name}
                        </span>
                        {item.addOns.length > 0 && (
                          <span className="item-detail">with {item.addOns.map((addOn) => addOn.name).join(', ')}</span>
                        )}
                        {item.specialRequest && <span className="item-detail">“{item.specialRequest}”</span>}
                        {item.status === 'SENT' && <span className="item-detail">Sent to kitchen</span>}
                        {item.movedFrom && <span className="item-tag">{item.movedFrom}</span>}
                        {highlighted && notes.has(item.orderItemId) && (
                          <span className="item-tag">{notes.get(item.orderItemId)}</span>
                        )}
                      </span>
                      <span className="item-price">{formatCents(item.lineTotalCents)}</span>
                    </>
                  )
                  return (
                    <li key={item.orderItemId}>
                      {selecting ? (
                        <label className="item-row item-row-selectable" data-selected={selected}>
                          <input
                            type="checkbox"
                            checked={selected}
                            disabled={busy}
                            onChange={() => onToggleItem(item)}
                            aria-label={item.name}
                          />
                          {body}
                        </label>
                      ) : (
                        <div className="item-row" data-highlighted={highlighted}>
                          {body}
                          {onRemove && (
                            <button
                              type="button"
                              className="remove-button"
                              aria-label={`Remove ${item.name}`}
                              title={removeBlock ?? `Remove ${item.name}`}
                              disabled={busy || Boolean(removeBlock)}
                              onClick={() => onRemove(item)}
                            >
                              ×
                            </button>
                          )}
                        </div>
                      )}
                    </li>
                  )
                })}
              </ul>
            )}
          </section>
        ))}
      </div>

      <div className="check-total">
        <span>Total</span>
        <span>{formatCents(check.totalCents)}</span>
      </div>

      {locked && !selecting && (
        <div className="notice notice-warning">
          <strong>{RULE_TEXT.lockedTitle}</strong>
          <span>{RULE_TEXT.partlyPaid}</span>
        </div>
      )}

      {children && <div className="check-buttons">{children}</div>}
    </section>
  )
}
