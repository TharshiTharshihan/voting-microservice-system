import { useState } from 'react'
import { Link } from 'react-router-dom'
import { castVote, fetchPolls } from '../api.js'

function plural(count, word) {
  return `${count.toLocaleString()} ${word}${count === 1 ? '' : 's'}`
}

function ordinal(place) {
  const tens = place % 100
  if (tens >= 11 && tens <= 13) return `${place}th`
  return `${place}${{ 1: 'st', 2: 'nd', 3: 'rd' }[place % 10] ?? 'th'}`
}

/** One plain sentence saying what the numbers mean for this voter. */
function summarize(poll, ranked) {
  const mine = ranked.find((option) => option.id === poll.myOptionId)
  if (poll.totalVotes === 1) return "You're the first to vote on this one."

  const leaders = ranked.filter((option) => option.votes === ranked[0].votes)
  if (leaders.length > 1) {
    const names = new Intl.ListFormat('en').format(leaders.map((option) => option.label))
    return leaders.includes(mine)
      ? `It's a tie at the top between ${names}, and your pick is one of them.`
      : `It's a tie at the top between ${names}.`
  }
  if (leaders[0] === mine) return `${mine.label} is in front with ${mine.percent}%, and that's your pick.`

  const place = ranked.filter((option) => option.votes > mine.votes).length + 1
  return `${leaders[0].label} is in front with ${leaders[0].percent}%. Your pick, ${mine.label}, is ${ordinal(place)}.`
}

function BallotHead({ position, total, totalVotes }) {
  return (
    <div className="ballot-head">
      <span>Ballot {position} of {total}</span>
      <span>{plural(totalVotes, 'vote')} so far</span>
    </div>
  )
}

export default function PollBallot({ poll, polls, position, token, nextPoll, onUpdated, onSessionExpired }) {
  const [selected, setSelected] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function handleSubmit(event) {
    event.preventDefault()
    if (selected == null) {
      setError('Choose one first.')
      return
    }
    setBusy(true)
    setError('')
    try {
      onUpdated(await castVote(token, poll.id, selected))
    } catch (failure) {
      if (failure.status === 401) {
        onSessionExpired()
        return
      }
      if (failure.status === 409) {
        // This email voted in another tab, so show the real result instead of an error.
        const latest = (await fetchPolls(token).catch(() => null))?.find((item) => item.id === poll.id)
        if (latest) {
          onUpdated(latest)
          return
        }
      }
      setError(failure.message)
      setBusy(false)
    }
  }

  if (poll.myOptionId != null) {
    return <Results poll={poll} polls={polls} position={position} nextPoll={nextPoll} />
  }

  return (
    <form onSubmit={handleSubmit}>
      <BallotHead position={position} total={polls.length} totalVotes={poll.totalVotes} />

      <div className="ballot-body">
        <h2 className="poll-question">{poll.question}</h2>
        {poll.note && <p className="poll-note">{poll.note}</p>}

        <fieldset className="choices" disabled={busy}>
          <legend className="visually-hidden">{poll.question}</legend>
          {poll.options.map((option) => (
            <label key={option.id} className={selected === option.id ? 'choice is-selected' : 'choice'}>
              <input
                type="radio"
                name={`poll-${poll.id}`}
                checked={selected === option.id}
                onChange={() => {
                  setSelected(option.id)
                  setError('')
                }}
              />
              <span className="choice-box" aria-hidden="true">
                <svg viewBox="0 0 22 22">
                  <path pathLength="1" d="M4 5 18 17" />
                  <path pathLength="1" d="M17.5 4 4.5 18" />
                </svg>
              </span>
              <span className="choice-label">{option.label}</span>
            </label>
          ))}
        </fieldset>

        {error && <p className="form-error" role="alert">{error}</p>}
      </div>

      <div className="ballot-foot">
        <button className="button" type="submit" disabled={busy}>
          {busy ? 'Sending…' : 'Cast vote'}
        </button>
        <span className="ballot-hint">Votes are final. You'll see the results straight after.</span>
        {nextPoll && <Link className="skip-link" to={`/polls/${nextPoll.id}`}>Skip for now</Link>}
      </div>
    </form>
  )
}

function Results({ poll, polls, position, nextPoll }) {
  const ranked = [...poll.options].sort((a, b) => b.votes - a.votes)

  return (
    <div>
      <BallotHead position={position} total={polls.length} totalVotes={poll.totalVotes} />

      <div className="ballot-body has-stamp">
        <span className="stamp" aria-hidden="true">Voted</span>
        <h2 className="poll-question">{poll.question}</h2>
        <p className="poll-note result-summary">{summarize(poll, ranked)}</p>

        <ul className="results">
          {ranked.map((option) => {
            const mine = option.id === poll.myOptionId
            return (
              <li key={option.id} className={mine ? 'result is-mine' : 'result'}>
                <div className="result-text">
                  <span className="result-label">
                    {option.label}
                    {mine && <span className="result-mine">your vote</span>}
                  </span>
                  <span className="result-count">
                    {option.percent}%
                    <small>{plural(option.votes, 'vote')}</small>
                  </span>
                </div>
                <div className="result-track" aria-hidden="true">
                  <div className="result-bar" style={{ width: `${option.percent}%` }} />
                </div>
              </li>
            )
          })}
        </ul>
      </div>

      <div className="ballot-foot">
        {nextPoll ? (
          <Link className="next-poll" to={`/polls/${nextPoll.id}`}>
            <span>Next question</span>
            <strong>{nextPoll.question}</strong>
            <span className="next-arrow" aria-hidden="true">→</span>
          </Link>
        ) : (
          <YourBallot polls={polls} />
        )}
      </div>
    </div>
  )
}

function YourBallot({ polls }) {
  return (
    <div className="your-ballot">
      <h3>That's your whole ballot. Thanks for voting.</h3>
      <dl>
        {polls.map((poll) => (
          <div key={poll.id}>
            <dt>{poll.question}</dt>
            <dd>{poll.options.find((option) => option.id === poll.myOptionId)?.label}</dd>
          </div>
        ))}
      </dl>
    </div>
  )
}
