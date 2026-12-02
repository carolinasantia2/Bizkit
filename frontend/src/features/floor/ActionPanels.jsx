import { formatCents, itemsOf, plural } from './floorApi.js'

/**
 * Wireframe 2.1: the panel for the selected items. One tap moves every
 * selected item to a course, sends them to another table, or splits them into
 * a new check; each is one Undo entry.
 */
export function SelectionPanel({ check, selectedItems, busy, onMoveCourse, onChooseTable, onSplit, onClear }) {
  const count = selectedItems.length
  const everyItem = count === itemsOf(check).length
  return (
    <div className="action-panel">
      <h2 className="panel-title">{count === 0 ? 'Select items' : `${plural(count, 'item')} selected`}</h2>
      {count === 0 && <p className="panel-subtitle">Tick the items to move, then choose what to do.</p>}

      <h3 className="section-label">Move to course</h3>
      <div className="option-row">
        {check.courses.map((course) => {
          const already = count > 0 && selectedItems.every((item) => item.courseId === course.courseId)
          return (
            <button
              key={course.courseId}
              type="button"
              className="option-button"
              disabled={busy || count === 0 || already}
              title={already ? `Already in ${course.courseName}` : undefined}
              onClick={() => onMoveCourse(course.courseId)}
            >
              {course.courseName}
            </button>
          )
        })}
      </div>

      <h3 className="section-label">Move to another table</h3>
      <button type="button" className="option-button option-button-wide" disabled={busy || count === 0} onClick={onChooseTable}>
        Choose table…
      </button>

      <h3 className="section-label">Split</h3>
      <button
        type="button"
        className="option-button option-button-wide"
        disabled={busy || count === 0 || everyItem}
        title={everyItem ? 'Splitting every item would leave this check empty.' : undefined}
        onClick={onSplit}
      >
        Move into a new check
      </button>

      <div className="panel-footer">
        <button type="button" className="link-button" onClick={onClear} disabled={busy || count === 0}>
          Clear selection
        </button>
      </div>
    </div>
  )
}

/**
 * Wireframe 2.7: once a check has any payment, the actions that take items
 * off it are shown disabled with the reason, while adding and paying stay
 * available (docs/api.md section 6).
 */
export function LockedPanel({ check, sentNote }) {
  return (
    <div className="action-panel">
      <h2 className="panel-title">Change items</h2>
      <p className="panel-subtitle">
        These actions take items off the check, so they are disabled while it has a payment.
      </p>

      <h3 className="section-label">Move to course</h3>
      <div className="option-row">
        {check.courses.map((course) => (
          <button key={course.courseId} type="button" className="option-button" disabled>
            {course.courseName}
          </button>
        ))}
      </div>

      <h3 className="section-label">Move to another table</h3>
      <button type="button" className="option-button option-button-wide" disabled>
        Choose table…
      </button>

      <h3 className="section-label">Split</h3>
      <button type="button" className="option-button option-button-wide" disabled>
        Move into a new check
      </button>

      <div className="info-box">
        <strong>Still allowed</strong>
        <span>
          Add items, send to the kitchen, take the rest of the payment, and merge items in from another table. These
          only raise the balance.
        </span>
      </div>

      <div className="info-box panel-footer-box">
        <strong>Sent items</strong>
        <span>{sentNote}</span>
      </div>
    </div>
  )
}

/** Wireframe 2.5: every check on the table; each pays on its own. */
export function ChecksOnTablePanel({ tableNumber, checks, activeCheckId, onPick, onNewCheck }) {
  return (
    <div className="action-panel">
      <h2 className="panel-title">Checks on Table {tableNumber}</h2>
      <p className="panel-subtitle">
        Each check pays on its own. {checks.length === 2 ? 'Both stay' : 'They all stay'} on Table {tableNumber} until
        paid.
      </p>
      <div className="check-cards">
        {checks.map((check) => (
          <button
            key={check.checkId}
            type="button"
            className="check-card"
            aria-pressed={check.checkId === activeCheckId}
            onClick={() => onPick(check.checkId)}
          >
            <span>{check.checkLabel}</span>
            <span className="check-card-detail">
              {plural(itemsOf(check).length, 'item')} · {formatCents(check.totalCents)}
            </span>
          </button>
        ))}
      </div>
      <div className="panel-footer">
        <button
          type="button"
          className="button button-block"
          disabled={!onNewCheck}
          title={onNewCheck ? undefined : 'Opening a check comes with the order endpoints (#14).'}
          onClick={onNewCheck}
        >
          + New check
        </button>
      </div>
    </div>
  )
}

/** Stand-in for Carolina's menu panel (wireframes 1.2 to 1.4, issue #17). */
export function MenuPlaceholder() {
  return (
    <div className="action-panel action-panel-placeholder">
      <h2 className="panel-title">Menu</h2>
      <p className="panel-subtitle">
        The menu browser (search, Food and Drinks, groups, items and add-ons) plugs in here. Built in issue #17.
      </p>
    </div>
  )
}
