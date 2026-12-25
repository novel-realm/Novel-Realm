import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { ModerationScreen } from '@/features/admin/moderation'
import type { ModerationActionResponse } from '@/lib/api/schema'
import { CASES, CONVERSATION_CASE, HIDDEN_MESSAGE, POST_CASE, REPLY_CASE } from '../../../../../../support/moderation-cases'
import { renderAdminPage } from '../../../../../../support/render-admin-page'
import { stubApi, type StubAnswers } from '../../../../../../support/stub-api'

const SETTLED = () => Response.json({ code: 'CASE_NOT_OPEN', message: 'Ce signalement est déjà traité.' }, { status: 404 })

let waiting = [...CASES]

/** Settles a case of the stubbed server, which answers with the line of the log. */
const settle = (id: number, action: Partial<ModerationActionResponse>) => () => {
  waiting = waiting.filter((one) => one.id !== id)

  return { ...HIDDEN_MESSAGE, ...action }
}

const ANSWERS: StubAnswers = {
  'GET /api/admin/moderation/cases': () => ({ items: waiting, nextCursor: null }),
  'GET /api/admin/moderation/cases/11': () => (waiting.some((one) => one.id === 11) ? REPLY_CASE : SETTLED()),
  'GET /api/admin/moderation/cases/12': POST_CASE,
  'GET /api/admin/moderation/cases/13': CONVERSATION_CASE,
  'GET /api/admin/moderation/actions': { actions: [], total: 0 },
  'GET /api/admin/insight/messages': { messages: [], total: 0 },
  'POST /api/admin/moderation/cases/11/decision': settle(11, {}),
  'POST /api/admin/moderation/cases/12/decision': settle(12, { pseudo: 'Arcadia', kind: 'HID_UNTIL_CHAPTER', detail: '540' }),
}

function showQueue(answers: StubAnswers = {}) {
  const api = stubApi({ ...ANSWERS, ...answers })

  renderAdminPage(
    <ToastProvider>
      <ModerationScreen />
    </ToastProvider>,
  )

  return api
}

function sentTo(api: ReturnType<typeof stubApi>): unknown[] {
  return api.mock.calls.flatMap(([, init]) =>
    init?.method === 'POST' && typeof init.body === 'string' ? [JSON.parse(init.body) as unknown] : [],
  )
}

const titled = (name: string) => screen.findByRole('heading', { name })
const theForm = () => screen.findByRole('textbox', { name: /^Message envoyé à/ })

beforeEach(() => {
  waiting = [...CASES]
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('CaseDesk', () => {
  it('applies the advised decision, says what was done and opens the next case', async () => {
    const api = showQueue()

    expect(await theForm()).toHaveValue('Your message has been hidden. Reason: harassment.')
    await userEvent.click(screen.getByRole('button', { name: 'Masquer le message' }))

    expect(await titled('Shadow Slave')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Zeph : message masqué')
    expect(sentTo(api)).toEqual([
      {
        move: 'HIDE',
        reason: 'HARASSMENT',
        suspension: null,
        chapter: null,
        message: 'Your message has been hidden. Reason: harassment.',
      },
    ])
    await waitFor(() => {
      expect(within(screen.getByRole('navigation', { name: 'Cas à traiter' })).getAllByRole('button')).toHaveLength(2)
    })
  })

  it('sends the chapter, the suspension and the words the moderator chose', async () => {
    const api = showQueue()

    await userEvent.click(await screen.findByRole('button', { name: /Arcadia/ }))
    const chapter = await screen.findByRole('spinbutton', { name: 'Chapitre à avoir lu, sur 551' })

    expect(chapter).toHaveValue(551)
    await userEvent.clear(chapter)
    await userEvent.type(chapter, '540')
    expect(screen.getByRole('button', { name: 'Cacher jusqu’au chapitre 540' })).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Suspension' }), '7 jours')
    await userEvent.clear(await theForm())
    expect(screen.getByText('Sans texte, aucun mail ne part.')).toBeInTheDocument()
    await userEvent.type(await theForm(), 'Attention aux spoilers.')
    await userEvent.click(screen.getByRole('button', { name: 'Cacher et suspendre 7 jours' }))

    expect(await screen.findByText('Arcadia : caché jusqu’au chapitre 540')).toBeInTheDocument()
    expect(sentTo(api)).toEqual([
      { move: 'HIDE_UNTIL_CHAPTER', reason: 'SPOILER', suspension: 'SEVEN_DAYS', chapter: 540, message: 'Attention aux spoilers.' },
    ])
  })

  it('refuses a chapter the novel does not have', async () => {
    const api = showQueue()

    await userEvent.click(await screen.findByRole('button', { name: /Arcadia/ }))
    await userEvent.type(await screen.findByRole('spinbutton'), '0')
    await userEvent.click(screen.getByRole('button', { name: 'Cacher jusqu’au chapitre 5510' }))

    expect(screen.getByRole('spinbutton')).toBeInvalid()
    expect(sentTo(api)).toEqual([])
  })

  it('changes the decision with the reason, and the message with both', async () => {
    showQueue()
    await userEvent.click(await screen.findByRole('button', { name: /Arcadia/ }))
    await userEvent.type(await theForm(), ' Merci.')
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Raison' }), 'Spam')

    expect(screen.getByRole('combobox', { name: 'Décision' })).toHaveDisplayValue('Masquer le message')
    expect(await theForm()).toHaveValue('Your message has been hidden. Reason: spam.')
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Décision' }), 'Avertir le membre')
    expect(await theForm()).toHaveValue('This is a warning about something you posted. Reason: spam.')
  })

  it('settles a report without a cause, and tells nobody', async () => {
    const api = showQueue({ 'POST /api/admin/moderation/cases/11/decision': settle(11, { kind: 'DISMISSED' }) })

    await theForm()
    await userEvent.click(screen.getByRole('button', { name: 'Rien à signaler' }))

    expect(await screen.findByText('Zeph : rien à signaler')).toBeInTheDocument()
    expect(sentTo(api)).toEqual([{ move: 'DISMISS', reason: 'HARASSMENT', chapter: null, suspension: null, message: null }])
  })

  it('says that nothing waits once the last case is settled', async () => {
    waiting = CASES.slice(0, 1)
    showQueue()
    await theForm()
    await userEvent.click(screen.getByRole('button', { name: 'Masquer le message' }))

    expect(await screen.findByText('Tout est traité. Les prochains signalements arriveront ici.')).toBeInTheDocument()
  })

  it('goes from one case to the next and decides with the keyboard', async () => {
    const api = showQueue()

    await titled('Post de Mirobole')
    await userEvent.keyboard('j')
    expect(await titled('Shadow Slave')).toBeInTheDocument()
    await userEvent.keyboard('k')
    expect(await titled('Post de Mirobole')).toBeInTheDocument()
    await userEvent.keyboard('m')
    await screen.findByText('Zeph : message masqué')
    await titled('Shadow Slave')
    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Rien à signaler' })).toBeEnabled()
    })
    await userEvent.keyboard('r')

    await waitFor(() => {
      expect(sentTo(api)).toMatchObject([{ move: 'HIDE' }, { move: 'DISMISS' }])
    })
  })

  it('leaves the letters to a field, a dialog and the shortcuts of the browser', async () => {
    const api = showQueue()

    await userEvent.type(await theForm(), ' jkmr')
    expect(await theForm()).toHaveValue('Your message has been hidden. Reason: harassment. jkmr')
    await userEvent.click(document.body)
    await userEvent.keyboard('{Control>}r{/Control}')

    const dialog = document.createElement('div')

    dialog.setAttribute('role', 'dialog')
    document.body.append(dialog)
    await userEvent.keyboard('jmr')
    dialog.remove()

    expect(screen.getByRole('heading', { name: 'Post de Mirobole' })).toBeInTheDocument()
    expect(sentTo(api)).toEqual([])
  })

  it('says when somebody else settled the case first, reads the list again and leads to the next one', async () => {
    showQueue({
      'POST /api/admin/moderation/cases/11/decision': () => {
        waiting = waiting.filter((one) => one.id !== 11)

        return SETTLED()
      },
    })
    await userEvent.click(await screen.findByRole('button', { name: /Zeph/ }))
    await theForm()
    await userEvent.click(screen.getByRole('button', { name: 'Masquer le message' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Ce signalement est déjà traité.')
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /Zeph/ })).not.toBeInTheDocument()
    })
    await userEvent.click(screen.getByRole('button', { name: 'Voir le suivant' }))

    expect(await titled('Shadow Slave')).toBeInTheDocument()
  })

  it('keeps the case open when the server fails', async () => {
    showQueue({ 'POST /api/admin/moderation/cases/11/decision': Response.json({ message: 'Réessaie plus tard.' }, { status: 503 }) })
    await theForm()
    await userEvent.click(screen.getByRole('button', { name: 'Masquer le message' }))

    expect(await screen.findByText('Réessaie plus tard.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Post de Mirobole' })).toBeInTheDocument()
  })
})
