import { useEffect, useState } from 'react'
import { Link, Navigate, useParams } from 'react-router-dom'
import { fetchPolls } from '../api.js'
import PollBallot from '../components/PollBallot.jsx'

function myChoice(poll) {
  return poll.options.find((option) => option.id === poll.myOptionId)
}

export default function Polls({ session, onSignOut }) {
  const { pollId } = useParams()
  const [polls, setPolls] = useState(null)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [showWelcome, setShowWelcome] = useState(Boolean(session.newAccount))

  useEffect(() => {
    let ignore = false
    fetchPolls(session.token)
      .then((result) => {
        if (!ignore) {
          setPolls(result)
          setError('')
        }
      })
      .catch((failure) => {
        if (ignore) return
        if (failure.status === 401) onSignOut()
        else setError(failure.message)
      })
    return () => {
      ignore = true
    }
  }, [session.token, onSignOut, attempt])

  function handlePollUpdated(updated) {
    setPolls((current) => current.map((poll) => (poll.id === updated.id ? updated : poll)))
  }

  // The home URL opens the first unanswered poll. Moving to that poll's own URL
  // keeps the page on it after voting, so the results stay on screen.
  if (polls?.length && !pollId) {
    const firstOpen = polls.find((poll) => poll.myOptionId == null) ?? polls[0]
    return <Navigate to={`/polls/${firstOpen.id}`} replace />
  }

  const current = polls?.find((poll) => String(poll.id) === pollId)
  const position = polls && current ? polls.indexOf(current) + 1 : 0
  const nextOpen = polls?.find((poll) => poll.myOptionId == null && poll.id !== current?.id)
  const votedCount = polls?.filter((poll) => poll.myOptionId != null).length ?? 0

  return (
    <div className="desk">
      <header className="masthead">
        <div className="masthead-inner">
          <Link to="/" className="wordmark">
            <svg viewBox="0 0 16 16" width="20" height="20" aria-hidden="true">
              <rect width="16" height="16" fill="#ffe14a" />
              <path d="M3.5 3.5 12.5 12.5M12.5 3.5 3.5 12.5" stroke="#191919" strokeWidth="2.2" />
            </svg>
            Show of Hands
          </Link>

          {polls && (
            <div className="progress" role="img" aria-label={`${votedCount} of ${polls.length} polls voted`}>
              <span className="progress-cells" aria-hidden="true">
                {polls.map((poll) => (
                  <span key={poll.id} className={poll.myOptionId != null ? 'progress-cell is-done' : 'progress-cell'} />
                ))}
              </span>
              <span aria-hidden="true">{votedCount} of {polls.length} voted</span>
            </div>
          )}

          <div className="masthead-user">
            <span className="masthead-email" title={session.email}>{session.email}</span>
            <button className="link-button" onClick={onSignOut}>Sign out</button>
          </div>
        </div>
      </header>

      {showWelcome && (
        <div className="new-account">
          <p>Account created for <strong>{session.email}</strong>. Use the same password next time.</p>
          <button className="link-button" onClick={() => setShowWelcome(false)}>Dismiss</button>
        </div>
      )}

      <div className="page">
        {error && (
          <div className="load-error" role="alert">
            <p>{error}</p>
            <button className="link-button" onClick={() => setAttempt((count) => count + 1)}>Try again</button>
          </div>
        )}

        {!polls && !error && <p className="loading">Counting the votes…</p>}

        {polls?.length === 0 && <p className="loading">There are no questions to vote on yet. Check back later.</p>}

        {polls?.length > 0 && (
          <div className="layout">
            <nav className="poll-index" aria-label="Polls">
              <ol>
                {polls.map((poll, index) => {
                  const choice = myChoice(poll)
                  const active = poll.id === current?.id
                  return (
                    <li key={poll.id}>
                      <Link
                        to={`/polls/${poll.id}`}
                        className={active ? 'poll-link is-active' : 'poll-link'}
                        aria-current={active ? 'page' : undefined}
                      >
                        <span className={choice ? 'poll-link-number is-voted' : 'poll-link-number'}>{index + 1}</span>
                        <span className="poll-link-text">
                          <span className="poll-link-question">{poll.question}</span>
                          <span className="poll-link-status">
                            {choice ? `You picked ${choice.label}` : 'Not voted yet'}
                          </span>
                        </span>
                      </Link>
                    </li>
                  )
                })}
              </ol>
            </nav>

            <section className="ballot">
              {current ? (
                <PollBallot
                  key={current.id}
                  poll={current}
                  polls={polls}
                  position={position}
                  token={session.token}
                  nextPoll={nextOpen}
                  onUpdated={handlePollUpdated}
                  onSessionExpired={onSignOut}
                />
              ) : (
                <p className="ballot-missing">That poll doesn't exist. <Link to="/">See the others</Link>.</p>
              )}
            </section>
          </div>
        )}
      </div>
    </div>
  )
}
