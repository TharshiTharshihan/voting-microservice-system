import { describe, expect, it, vi } from 'vitest'
import { ApiError, createPoll, deletePoll, fetchAdminStats, signIn } from './api.js'

function reply(status, body) {
  return Promise.resolve({
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  })
}

describe('api', () => {
  it('signs in with a JSON body', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockReturnValue(reply(200, { token: 't', email: 'a@b.com' }))

    await expect(signIn('a@b.com', 'secret-pass')).resolves.toEqual({ token: 't', email: 'a@b.com' })

    const [url, options] = fetch.mock.calls[0]
    expect(url).toBe('http://auth.test/api/auth/signin')
    expect(JSON.parse(options.body)).toEqual({ email: 'a@b.com', password: 'secret-pass' })
  })

  it("shows the server's message when a request fails", async () => {
    vi.spyOn(globalThis, 'fetch').mockReturnValue(reply(401, { message: 'Wrong password for this email.' }))

    const failure = await signIn('a@b.com', 'wrong-pass').catch((error) => error)

    expect(failure).toBeInstanceOf(ApiError)
    expect(failure.status).toBe(401)
    expect(failure.message).toBe('Wrong password for this email.')
  })

  it('explains when a service is unreachable', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(signIn('a@b.com', 'secret-pass')).rejects.toMatchObject({
      status: 0,
      message: "Can't reach the server. Is the service running?",
    })
  })

  it('combines the admin totals from both services', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation((url) =>
      url.startsWith('http://auth.test')
        ? reply(200, { registeredUsers: 5 })
        : reply(200, { peopleVoted: 3, totalVotes: 9, polls: [] }),
    )

    await expect(fetchAdminStats('token')).resolves.toEqual({
      registeredUsers: 5, peopleVoted: 3, totalVotes: 9, polls: [],
    })
    expect(fetch).toHaveBeenCalledTimes(2)
    for (const [, options] of fetch.mock.calls) {
      expect(options.headers.Authorization).toBe('Bearer token')
    }
  })

  it('sends the super password with every question change', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockReturnValue(reply(204))

    await createPoll('token', 'super', { question: 'Q?', options: [] })
    await deletePoll('token', 'super', 7)

    expect(fetch.mock.calls[0][1].headers['X-Super-Password']).toBe('super')
    expect(fetch.mock.calls[1][0]).toBe('http://voting.test/api/admin/polls/7')
    expect(fetch.mock.calls[1][1]).toMatchObject({ method: 'DELETE', headers: { 'X-Super-Password': 'super' } })
  })
})
