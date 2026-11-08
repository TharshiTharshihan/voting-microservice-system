import { useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { clearSession, loadSession, saveSession } from './api.js'
import SignIn from './pages/SignIn.jsx'
import Polls from './pages/Polls.jsx'
import Admin from './pages/Admin.jsx'

export default function App() {
  const [session, setSession] = useState(loadSession)

  function handleSignedIn(result) {
    const next = { token: result.token, email: result.email, admin: result.admin }
    saveSession(next)
    // newAccount isn't stored, so the welcome line only shows right after the first sign-in.
    setSession({ ...next, newAccount: result.newAccount })
  }

  function handleSignOut() {
    clearSession()
    setSession(null)
  }

  function votingPage() {
    if (!session) return <Navigate to="/signin" replace />
    if (session.admin) return <Navigate to="/admin" replace />
    return <Polls session={session} onSignOut={handleSignOut} />
  }

  function adminPage() {
    if (!session) return <Navigate to="/signin" replace />
    if (!session.admin) return <Navigate to="/" replace />
    return <Admin session={session} onSignOut={handleSignOut} />
  }

  return (
    <BrowserRouter>
      <Routes>
        <Route
          path="/signin"
          element={session ? <Navigate to="/" replace /> : <SignIn onSignedIn={handleSignedIn} />}
        />
        <Route path="/" element={votingPage()} />
        <Route path="/polls/:pollId" element={votingPage()} />
        <Route path="/admin" element={adminPage()} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}
