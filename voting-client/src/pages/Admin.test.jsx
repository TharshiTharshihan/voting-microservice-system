import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Admin from './Admin.jsx'
import { ApiError, checkSuperPassword, createPoll, deletePoll, fetchAdminStats, updatePoll } from '../api.js'

vi.mock('../api.js', async (importOriginal) => ({
  ...(await importOriginal()),
  fetchAdminStats: vi.fn(),
  checkSuperPassword: vi.fn(),
  createPoll: vi.fn(),
  updatePoll: vi.fn(),
  deletePoll: vi.fn(),
}))

const session = { token: 'admin-token', email: 'admin@gmail.com', admin: true }

const stats = {
  registeredUsers: 4,
  peopleVoted: 2,
  totalVotes: 3,
  polls: [
    {
      id: 1,
      question: 'Tabs or spaces?',
      note: '',
      totalVotes: 3,
      options: [
        { id: 10, label: 'Tabs', votes: 1, percent: 33 },
        { id: 11, label: 'Spaces', votes: 2, percent: 67 },
        { id: 12, label: 'Both', votes: 0, percent: 0 },
      ],
    },
  ],
}

function renderAdmin(onSignOut = vi.fn()) {
  render(<Admin session={session} onSignOut={onSignOut} />)
  return { user: userEvent.setup(), onSignOut }
}

describe('Admin', () => {
  beforeEach(() => {
    vi.mocked(fetchAdminStats).mockReset().mockResolvedValue(stats)
    vi.mocked(checkSuperPassword).mockReset()
    vi.mocked(createPoll).mockReset()
    vi.mocked(updatePoll).mockReset()
    vi.mocked(deletePoll).mockReset()
  })

  it('shows the totals, turnout and each option, most votes first', async () => {
    renderAdmin()

    expect(await screen.findByText('Registered users')).toBeInTheDocument()
    expect(screen.getByText('50%')).toBeInTheDocument()

    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
    expect(rows.map((row) => row.cells[0].textContent)).toEqual(['Spaces', 'Tabs', 'Both'])
    expect(rows[0].cells[2]).toHaveTextContent('67%')
  })

  it('signs out when the session has expired', async () => {
    vi.mocked(fetchAdminStats).mockRejectedValue(new ApiError(401, 'Please sign in again.'))
    const { onSignOut } = renderAdmin()

    await vi.waitFor(() => expect(onSignOut).toHaveBeenCalled())
  })

  it('needs the super password before the add form opens', async () => {
    vi.mocked(checkSuperPassword).mockRejectedValueOnce(new ApiError(403, 'Wrong super password.'))
    vi.mocked(createPoll).mockResolvedValue({ id: 2 })
    const { user } = renderAdmin()

    await user.click(await screen.findByRole('button', { name: 'Add question' }))
    await user.type(screen.getByLabelText('Super password'), 'guess')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    expect(await screen.findByText('Wrong super password.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Question')).not.toBeInTheDocument()

    vi.mocked(checkSuperPassword).mockResolvedValue(null)
    await user.clear(screen.getByLabelText('Super password'))
    await user.type(screen.getByLabelText('Super password'), 'right')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    await user.type(await screen.findByLabelText('Question'), 'Light or dark theme?')
    await user.type(screen.getByLabelText('Option 1'), 'Light')
    await user.type(screen.getByLabelText('Option 2'), 'Dark')
    // jsdom doesn't hide the page behind an open dialog, so look only inside the dialog.
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Add question' }))

    expect(createPoll).toHaveBeenCalledWith('admin-token', 'right', {
      question: 'Light or dark theme?',
      note: '',
      options: [{ id: null, label: 'Light' }, { id: null, label: 'Dark' }],
    })
    expect(await screen.findByText('Question added.')).toBeInTheDocument()
  })

  it("doesn't let an option with votes be removed when editing", async () => {
    vi.mocked(checkSuperPassword).mockResolvedValue(null)
    const { user } = renderAdmin()

    await user.click(await screen.findByRole('button', { name: 'Edit "Tabs or spaces?"' }))
    await user.type(screen.getByLabelText('Super password'), 'right')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    expect(await screen.findByRole('button', { name: 'Remove option 1' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Remove option 3' })).toBeEnabled()
  })

  it('warns how many votes a delete removes, then deletes with the super password', async () => {
    vi.mocked(deletePoll).mockResolvedValue(null)
    const { user } = renderAdmin()

    await user.click(await screen.findByRole('button', { name: 'Delete "Tabs or spaces?"' }))

    expect(screen.getByText(/its 3 votes will be deleted/)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Super password'), 'right')
    await user.click(screen.getByRole('button', { name: 'Delete question' }))

    expect(deletePoll).toHaveBeenCalledWith('admin-token', 'right', 1)
    expect(await screen.findByText('Question deleted.')).toBeInTheDocument()
  })
})
