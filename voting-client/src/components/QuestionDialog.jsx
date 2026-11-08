import { useEffect, useRef, useState } from 'react'
import { checkSuperPassword, createPoll, deletePoll, updatePoll } from '../api.js'

const MIN_OPTIONS = 2
const MAX_OPTIONS = 10

function plural(count, word) {
  return `${count.toLocaleString()} ${word}${count === 1 ? '' : 's'}`
}

/**
 * Asks for the super password, then adds, edits or deletes a question.
 * action is { type: 'add' }, { type: 'edit', poll } or { type: 'delete', poll }.
 */
export default function QuestionDialog({ action, token, onDone, onClose, onSessionExpired }) {
  const dialogRef = useRef(null)
  // Kept only while this dialog is open, so it's never saved in the browser.
  const [superPassword, setSuperPassword] = useState(null)

  useEffect(() => {
    // React's development mode runs this twice, and an open dialog can't be opened again.
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  const titles = { add: 'Add a question', edit: 'Edit question', delete: 'Delete question' }

  return (
    <dialog ref={dialogRef} className="dialog" aria-labelledby="dialog-title" onClose={onClose}>
      <h2 id="dialog-title">{titles[action.type]}</h2>
      {superPassword == null ? (
        <PasswordStep
          action={action}
          token={token}
          onAccepted={setSuperPassword}
          onDone={onDone}
          onClose={onClose}
          onSessionExpired={onSessionExpired}
        />
      ) : (
        <QuestionForm
          poll={action.poll}
          token={token}
          superPassword={superPassword}
          onDone={onDone}
          onClose={onClose}
          onSessionExpired={onSessionExpired}
        />
      )}
    </dialog>
  )
}

function PasswordStep({ action, token, onAccepted, onDone, onClose, onSessionExpired }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const deleting = action.type === 'delete'

  async function handleSubmit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      if (deleting) {
        await deletePoll(token, password, action.poll.id)
        onDone('Question deleted.')
      } else {
        await checkSuperPassword(token, password)
        onAccepted(password)
      }
    } catch (failure) {
      if (failure.status === 401) {
        onSessionExpired()
        return
      }
      setError(failure.message)
      setBusy(false)
    }
  }

  return (
    <form onSubmit={handleSubmit}>
      {deleting && (
        <div className="dialog-warning">
          <p className="dialog-question">{action.poll.question}</p>
          <p>
            {action.poll.totalVotes > 0
              ? `This question and its ${plural(action.poll.totalVotes, 'vote')} will be deleted.`
              : 'This question will be deleted. It has no votes.'}
            {' '}This can't be undone.
          </p>
        </div>
      )}

      <label htmlFor="super-password">Super password</label>
      <input
        id="super-password"
        className="field"
        type="password"
        autoComplete="off"
        required
        autoFocus
        value={password}
        onChange={(event) => setPassword(event.target.value)}
      />
      <p className="dialog-help">Only the site owner has this. The admin login alone can't change questions.</p>

      {error && <p className="form-error" role="alert">{error}</p>}

      <div className="dialog-actions">
        <button className={deleting ? 'button button-danger' : 'button'} type="submit" disabled={busy}>
          {busy ? (deleting ? 'Deleting…' : 'Checking…') : deleting ? 'Delete question' : 'Continue'}
        </button>
        <button className="link-button" type="button" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}

let nextKey = 0

function toRow(option) {
  nextKey += 1
  return { key: nextKey, id: option?.id ?? null, label: option?.label ?? '', votes: option?.votes ?? 0 }
}

function QuestionForm({ poll, token, superPassword, onDone, onClose, onSessionExpired }) {
  const [question, setQuestion] = useState(poll?.question ?? '')
  const [note, setNote] = useState(poll?.note ?? '')
  const [rows, setRows] = useState(() => (poll ? poll.options.map(toRow) : [toRow(), toRow()]))
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  function updateRow(key, label) {
    setRows((current) => current.map((row) => (row.key === key ? { ...row, label } : row)))
  }

  function moveRow(index, step) {
    setRows((current) => {
      const next = [...current]
      ;[next[index], next[index + step]] = [next[index + step], next[index]]
      return next
    })
  }

  async function handleSubmit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    const body = {
      question,
      note,
      options: rows.map((row) => ({ id: row.id, label: row.label })),
    }
    try {
      if (poll) {
        await updatePoll(token, superPassword, poll.id, body)
        onDone('Question saved.')
      } else {
        await createPoll(token, superPassword, body)
        onDone('Question added.')
      }
    } catch (failure) {
      if (failure.status === 401) {
        onSessionExpired()
        return
      }
      setError(failure.message)
      setBusy(false)
    }
  }

  return (
    <form onSubmit={handleSubmit}>
      <label htmlFor="question">Question</label>
      <input
        id="question"
        className="field"
        required
        maxLength={200}
        autoFocus
        value={question}
        onChange={(event) => setQuestion(event.target.value)}
      />

      <label htmlFor="note">Note <span className="optional">(optional)</span></label>
      <input
        id="note"
        className="field"
        maxLength={200}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />

      <fieldset className="option-rows">
        <legend>Options</legend>
        {poll?.totalVotes > 0 && (
          <p className="dialog-help">Options with votes can be renamed but not removed.</p>
        )}
        <ol>
          {rows.map((row, index) => (
            <li key={row.key}>
              <input
                className="field"
                aria-label={`Option ${index + 1}`}
                required
                maxLength={100}
                value={row.label}
                onChange={(event) => updateRow(row.key, event.target.value)}
              />
              <span className="option-votes">{row.votes > 0 ? plural(row.votes, 'vote') : ''}</span>
              <span className="option-tools">
                <button type="button" className="link-button" disabled={index === 0}
                  aria-label={`Move option ${index + 1} up`} onClick={() => moveRow(index, -1)}>Up</button>
                <button type="button" className="link-button" disabled={index === rows.length - 1}
                  aria-label={`Move option ${index + 1} down`} onClick={() => moveRow(index, 1)}>Down</button>
                <button type="button" className="link-button"
                  disabled={rows.length <= MIN_OPTIONS || row.votes > 0}
                  title={row.votes > 0 ? 'This option has votes' : undefined}
                  aria-label={`Remove option ${index + 1}`}
                  onClick={() => setRows((current) => current.filter((item) => item.key !== row.key))}>
                  Remove
                </button>
              </span>
            </li>
          ))}
        </ol>
        {rows.length < MAX_OPTIONS && (
          <button type="button" className="link-button" onClick={() => setRows((current) => [...current, toRow()])}>
            Add an option
          </button>
        )}
      </fieldset>

      {error && <p className="form-error" role="alert">{error}</p>}

      <div className="dialog-actions">
        <button className="button" type="submit" disabled={busy}>
          {busy ? 'Saving…' : poll ? 'Save changes' : 'Add question'}
        </button>
        <button className="link-button" type="button" onClick={onClose}>Cancel</button>
      </div>
    </form>
  )
}
