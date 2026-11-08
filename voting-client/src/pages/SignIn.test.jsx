import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SignIn from './SignIn.jsx'
import { ApiError, signIn } from '../api.js'

vi.mock('../api.js', async (importOriginal) => ({
  ...(await importOriginal()),
  signIn: vi.fn(),
}))

describe('SignIn', () => {
  beforeEach(() => {
    signIn.mockReset()
  })

  async function fillIn(email, password) {
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), email)
    await user.type(screen.getByLabelText('Password'), password)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
  }

  it('passes the result on after a successful sign-in', async () => {
    const result = { token: 't', email: 'me@example.com', newAccount: true, admin: false }
    signIn.mockResolvedValue(result)
    const onSignedIn = vi.fn()
    render(<SignIn onSignedIn={onSignedIn} />)

    await fillIn('me@example.com', 'correct-horse')

    expect(signIn).toHaveBeenCalledWith('me@example.com', 'correct-horse')
    expect(onSignedIn).toHaveBeenCalledWith(result)
  })

  it("shows the server's error and lets the user try again", async () => {
    signIn.mockRejectedValue(new ApiError(401, 'Wrong password for this email.'))
    const onSignedIn = vi.fn()
    render(<SignIn onSignedIn={onSignedIn} />)

    await fillIn('me@example.com', 'wrong-horse')

    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong password for this email.')
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled()
    expect(onSignedIn).not.toHaveBeenCalled()
  })

  it('shows the demo admin login', () => {
    render(<SignIn onSignedIn={vi.fn()} />)

    expect(screen.getByText('admin@gmail.com')).toBeInTheDocument()
    expect(screen.getByText('admin123')).toBeInTheDocument()
  })
})
