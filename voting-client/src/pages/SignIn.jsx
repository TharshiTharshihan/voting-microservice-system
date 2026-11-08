import { useState } from 'react'
import { signIn } from '../api.js'

const ARGUMENTS = [
  ['Python', 'Java'],
  ['React', 'Vue'],
  ['Postgres', 'MySQL'],
  ['VS Code', 'Vim'],
]

function EyeIcon({ crossed }) {
  return (
    <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
      <path d="M2 12s3.6-6.5 10-6.5S22 12 22 12s-3.6 6.5-10 6.5S2 12 2 12Z" />
      <circle cx="12" cy="12" r="3" />
      {crossed && <path d="M4 3.5 20 20.5" strokeWidth="2.2" />}
    </svg>
  )
}

function TallyMarks() {
  return (
    <svg className="tally-marks" viewBox="0 0 196 48" fill="none" stroke="currentColor" strokeWidth="3.4" strokeLinecap="round" aria-hidden="true">
      <path d="M8 6 6 42M20 4l-1 39M32 6l1 37M44 5l-2 38M1 35 51 12" />
      <path d="M78 5l-2 38M90 6l1 37M102 4l-1 39M114 6l1 36M71 13l50 23" />
      <path d="M148 6l-1 37M160 4l1 39M172 6l-2 36" />
    </svg>
  )
}

export default function SignIn({ onSignedIn }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [capsLock, setCapsLock] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    setBusy(true)
    // Hide the password again so it isn't left on screen while the request runs.
    setShowPassword(false)
    try {
      onSignedIn(await signIn(email, password))
    } catch (failure) {
      setError(failure.message)
      setBusy(false)
    }
  }

  function checkCapsLock(event) {
    setCapsLock(event.getModifierState?.('CapsLock') ?? false)
  }

  return (
    <div className="signin">
      <section className="signin-panel">
        <h1 className="signin-name">Show of Hands</h1>

        <p className="arguments">
          {ARGUMENTS.map(([first, second]) => (
            <span className="argument" key={first}>
              {first} <span className="argument-or">or</span> {second}?
            </span>
          ))}
        </p>

        <div className="signin-panel-foot">
          <TallyMarks />
          <p>Four arguments developers never finish. Time to count.</p>
        </div>
      </section>

      <main className="signin-main">
        <form className="signin-form" onSubmit={handleSubmit}>
          <h2>Sign in to vote</h2>
          <p className="signin-rule">One email. One vote on each question.</p>

          <label htmlFor="email">Email</label>
          <input
            id="email"
            className="field"
            type="email"
            autoComplete="email"
            required
            autoFocus
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />

          <label htmlFor="password">Password</label>
          <div className="password-field">
            <input
              id="password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              required
              minLength={8}
              maxLength={72}
              aria-describedby="password-help"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              onKeyUp={checkCapsLock}
              onBlur={() => setCapsLock(false)}
            />
            <button
              type="button"
              className="eye-button"
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              title={showPassword ? 'Hide password' : 'Show password'}
              onClick={() => setShowPassword((shown) => !shown)}
            >
              <EyeIcon crossed={showPassword} />
            </button>
          </div>
          <p id="password-help" className={capsLock ? 'field-help is-warning' : 'field-help'}>
            {capsLock ? 'Caps Lock is on.' : 'At least 8 characters.'}
          </p>

          {error && <p className="form-error" role="alert">{error}</p>}

          <button className="button button-wide" type="submit" disabled={busy}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>

          <p className="signin-note">
            <strong>First time here?</strong> There's no signup. Just enter your email and choose a
            password, and your account is ready. Remember it, because there's no reset link yet.
          </p>

          <p className="signin-note">
            <strong>Want to see the vote counts?</strong> Sign in with the demo admin login:
            {' '}<code>admin@gmail.com</code> / <code>pass-admin123</code>
          </p>
        </form>
      </main>
    </div>
  )
}
