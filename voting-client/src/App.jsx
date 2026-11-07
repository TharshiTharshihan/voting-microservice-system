import { useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { clearSession, loadSession, saveSession } from './api.js'
import SignIn from './pages/SignIn.jsx'
import Polls from './pages/Polls.jsx'

export default function App() {
  const [session, setSession] = useState(loadSession)

  function handleSignedIn(result) {
    const next = { token: result.token, email: result.email }
    saveSession(next)
    // newAccount isn't stored, so the welcome line only shows right after the first sign-in.
    setSession({ ...next, newAccount: result.newAccount })
  }

  function handleSignOut() {
    clearSession()
    setSession(null)
  }

  return (
    <BrowserRouter>
      <Routes>
        <Route
          path="/signin"
          element={session ? <Navigate to="/" replace /> : <SignIn onSignedIn={handleSignedIn} />}
        />
        <Route
          path="/"
          element={session ? <Polls session={session} onSignOut={handleSignOut} /> : <Navigate to="/signin" replace />}
        />
        <Route
          path="/polls/:pollId"
          element={session ? <Polls session={session} onSignOut={handleSignOut} /> : <Navigate to="/signin" replace />}
        />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}
