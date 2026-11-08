// The browser calls each microservice directly.
const AUTH_URL = import.meta.env.VITE_AUTH_URL ?? 'http://localhost:8081'
const VOTING_URL = import.meta.env.VITE_VOTING_URL ?? 'http://localhost:8082'

const SESSION_KEY = 'show-of-hands.session'

export class ApiError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

async function request(url, options) {
  let response
  try {
    response = await fetch(url, options)
  } catch {
    throw new ApiError(0, "Can't reach the server. Is the service running?")
  }

  const body = await response.json().catch(() => null)
  if (!response.ok) {
    throw new ApiError(response.status, body?.message ?? 'Something went wrong. Try again.')
  }
  return body
}

function authHeaders(token) {
  return { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }
}

export function signIn(email, password) {
  return request(`${AUTH_URL}/api/auth/signin`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  })
}

export function fetchPolls(token) {
  return request(`${VOTING_URL}/api/polls`, { headers: authHeaders(token) })
}

export function castVote(token, pollId, optionId) {
  return request(`${VOTING_URL}/api/polls/${pollId}/votes`, {
    method: 'POST',
    headers: authHeaders(token),
    body: JSON.stringify({ optionId }),
  })
}

// Users live in auth-service and votes in voting-service, so the panel asks both.
export async function fetchAdminStats(token) {
  const [users, votes] = await Promise.all([
    request(`${AUTH_URL}/api/admin/stats`, { headers: authHeaders(token) }),
    request(`${VOTING_URL}/api/admin/stats`, { headers: authHeaders(token) }),
  ])
  return { ...users, ...votes }
}

// voting-service checks the super password again on every change, not just once.
function superHeaders(token, superPassword) {
  return { ...authHeaders(token), 'X-Super-Password': superPassword }
}

export function checkSuperPassword(token, superPassword) {
  return request(`${VOTING_URL}/api/admin/super-password/check`, {
    method: 'POST',
    headers: superHeaders(token, superPassword),
  })
}

export function createPoll(token, superPassword, poll) {
  return request(`${VOTING_URL}/api/admin/polls`, {
    method: 'POST',
    headers: superHeaders(token, superPassword),
    body: JSON.stringify(poll),
  })
}

export function updatePoll(token, superPassword, pollId, poll) {
  return request(`${VOTING_URL}/api/admin/polls/${pollId}`, {
    method: 'PUT',
    headers: superHeaders(token, superPassword),
    body: JSON.stringify(poll),
  })
}

export function deletePoll(token, superPassword, pollId) {
  return request(`${VOTING_URL}/api/admin/polls/${pollId}`, {
    method: 'DELETE',
    headers: superHeaders(token, superPassword),
  })
}

export function loadSession() {
  try {
    return JSON.parse(localStorage.getItem(SESSION_KEY))
  } catch {
    return null
  }
}

export function saveSession(session) {
  try {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session))
  } catch {
    // Private windows can block storage. The session then lasts until a reload.
  }
}

export function clearSession() {
  try {
    localStorage.removeItem(SESSION_KEY)
  } catch {
    // Nothing was stored.
  }
}
