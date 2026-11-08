import { useCallback, useEffect, useState } from 'react'
import { fetchAdminStats } from '../api.js'

function percentOf(part, whole) {
  return whole === 0 ? 0 : Math.round((part * 100) / whole)
}

function PollResults({ poll }) {
  const ranked = [...poll.options].sort((a, b) => b.votes - a.votes)
  const topVotes = ranked[0]?.votes ?? 0

  return (
    <section className="admin-poll">
      <h2>{poll.question}</h2>
      <p>{poll.totalVotes.toLocaleString()} {poll.totalVotes === 1 ? 'vote' : 'votes'}</p>

      <table className="admin-table">
        <thead>
          <tr>
            <th scope="col">Option</th>
            <th scope="col" className="admin-number">Votes</th>
            <th scope="col" className="admin-number">Share</th>
            <th scope="col" className="admin-bar-cell"><span className="visually-hidden">Bar</span></th>
          </tr>
        </thead>
        <tbody>
          {ranked.map((option) => (
            <tr key={option.id} className={topVotes > 0 && option.votes === topVotes ? 'is-leading' : undefined}>
              <td>{option.label}</td>
              <td className="admin-number">{option.votes.toLocaleString()}</td>
              <td className="admin-number">{option.percent}%</td>
              <td className="admin-bar-cell" aria-hidden="true">
                <div className="result-track">
                  {option.votes > 0 && <div className="result-bar" style={{ width: `${option.percent}%` }} />}
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}

export default function Admin({ session, onSignOut }) {
  const [stats, setStats] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(true)

  const load = useCallback(async () => {
    setBusy(true)
    try {
      setStats(await fetchAdminStats(session.token))
      setError('')
    } catch (failure) {
      if (failure.status === 401 || failure.status === 403) {
        onSignOut()
        return
      }
      setError(failure.message)
    }
    setBusy(false)
  }, [session.token, onSignOut])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div className="desk">
      <header className="masthead">
        <div className="masthead-inner">
          <span className="wordmark">
            <svg viewBox="0 0 16 16" width="20" height="20" aria-hidden="true">
              <rect width="16" height="16" fill="#ffe14a" />
              <path d="M3.5 3.5 12.5 12.5M12.5 3.5 3.5 12.5" stroke="#191919" strokeWidth="2.2" />
            </svg>
            Show of Hands
          </span>
          <div className="masthead-user">
            <span className="masthead-email" title={session.email}>{session.email}</span>
            <button className="link-button" onClick={onSignOut}>Sign out</button>
          </div>
        </div>
      </header>

      <main className="page admin-page">
        <div className="admin-head">
          <h1>Vote counts</h1>
          <button className="link-button" onClick={load} disabled={busy}>
            {busy && stats ? 'Refreshing…' : 'Refresh'}
          </button>
        </div>

        {error && (
          <div className="load-error" role="alert">
            <p>{error}</p>
          </div>
        )}

        {!stats && !error && <p className="loading">Counting the votes…</p>}

        {stats && (
          <>
            <dl className="admin-summary">
              <div>
                <dt>Registered users</dt>
                <dd>{stats.registeredUsers.toLocaleString()}</dd>
              </div>
              <div>
                <dt>People who voted</dt>
                <dd>{stats.peopleVoted.toLocaleString()}</dd>
              </div>
              <div>
                <dt>Turnout</dt>
                {/* Deleting a user keeps their votes, so voters can outnumber users. */}
                <dd>{Math.min(percentOf(stats.peopleVoted, stats.registeredUsers), 100)}%</dd>
              </div>
              <div>
                <dt>Votes cast</dt>
                <dd>{stats.totalVotes.toLocaleString()}</dd>
              </div>
            </dl>

            {stats.polls.map((poll) => <PollResults key={poll.id} poll={poll} />)}
          </>
        )}
      </main>
    </div>
  )
}
