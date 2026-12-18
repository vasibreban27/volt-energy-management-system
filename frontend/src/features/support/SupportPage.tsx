import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { ApiError, get, post } from '../../api/httpClient'
import { useAuth } from '../auth/authContext'
import './support.css'

interface SupportMessage {
  id: string
  userId: string
  question: string
  answer: string | null
  source: 'RULE' | 'AI' | 'UNAVAILABLE' | null
  status: 'PENDING' | 'ANSWERED'
  createdAt: string
  answeredAt: string | null
}

function isMessage(value: unknown): value is SupportMessage {
  if (!value || typeof value !== 'object') return false
  const message = value as Partial<SupportMessage>
  return typeof message.id === 'string' && typeof message.userId === 'string'
    && typeof message.question === 'string' && typeof message.createdAt === 'string'
    && (message.status === 'PENDING' || message.status === 'ANSWERED')
}

function mergeMessages(current: SupportMessage[], incoming: SupportMessage[]) {
  const byId = new Map(current.map((message) => [message.id, message]))
  for (const message of incoming) {
    const previous = byId.get(message.id)
    if (previous?.status === 'ANSWERED' && message.status === 'PENDING') continue
    byId.set(message.id, message)
  }
  return [...byId.values()].sort((a, b) => a.createdAt.localeCompare(b.createdAt)).slice(-50)
}

export default function SupportPage() {
  const { user } = useAuth()
  const [messages, setMessages] = useState<SupportMessage[]>([])
  const [question, setQuestion] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [connected, setConnected] = useState(false)
  const userId = user?.id

  useEffect(() => {
    if (!userId) return
    let active = true
    let socket: WebSocket | null = null
    let retry: ReturnType<typeof setTimeout> | null = null
    let retryDelay = 1000

    async function loadHistory() {
      try {
        const history = await authenticatedRequest(() => get<unknown>('/api/support/messages'))
        if (active && Array.isArray(history)) {
          setMessages((current) => mergeMessages(current, history.filter(isMessage)
            .filter((message) => message.userId === userId)))
        }
      } catch {
        if (active) setError('Istoricul nu a putut fi încărcat. Încearcă din nou mai târziu.')
      }
    }

    function connect() {
      if (!active || socket?.readyState === WebSocket.OPEN || socket?.readyState === WebSocket.CONNECTING) return
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const channel = new WebSocket(`${protocol}//${window.location.host}/ws/support`)
      socket = channel
      channel.onopen = () => {
        if (!active || socket !== channel) return
        retryDelay = 1000; setConnected(true); void loadHistory()
      }
      channel.onmessage = (event) => {
        if (!active || socket !== channel) return
        try {
          const value: unknown = JSON.parse(event.data)
          if (value && typeof value === 'object'
            && (value as { type?: string }).type === 'SUPPORT_REPLY'
            && isMessage(value) && value.userId === userId) {
            setMessages((current) => mergeMessages(current, [value]))
          }
        } catch { /* Ignore malformed events. */ }
      }
      channel.onerror = () => channel.close()
      channel.onclose = () => {
        if (!active || socket !== channel) return
        socket = null
        setConnected(false)
        retry = setTimeout(connect, retryDelay * (0.8 + Math.random() * 0.4))
        retryDelay = Math.min(retryDelay * 2, 30_000)
      }
    }

    function resume(event: PageTransitionEvent) {
      if (!event.persisted || !active) return
      if (retry) clearTimeout(retry)
      retry = null
      if (socket) { socket.onclose = null; socket.close(); socket = null }
      setConnected(false)
      void loadHistory()
      connect()
    }

    void loadHistory()
    connect()
    window.addEventListener('pageshow', resume)
    return () => {
      active = false
      window.removeEventListener('pageshow', resume)
      if (retry) clearTimeout(retry)
      socket?.close()
    }
  }, [userId])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const text = question.trim()
    if (text.length < 2 || text.length > 1000 || busy) return
    setBusy(true)
    setError('')
    try {
      const message = await authenticatedRequest(() => post<SupportMessage>('/api/support/messages', { question: text }))
      setMessages((current) => mergeMessages(current, [message]))
      setQuestion('')
    } catch (cause) {
      setError(
        cause instanceof ApiError && cause.status === 429
          ? 'Ai trimis multe întrebări pentru asistent. Așteaptă răspunsurile anterioare sau încearcă din nou mai târziu.'
          : 'Mesajul nu a putut fi trimis. Încearcă din nou.',
      )
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="support-page">
      <header className="support-header">
        <span className="form-eyebrow">ASISTENȚĂ</span>
        <h1>Suport pentru clienți</h1>
        <p>Întreabă despre cont, dispozitive, consum sau alerte. Întrebările uzuale primesc răspuns imediat.</p>
        <small aria-live="polite">{connected ? 'Actualizările răspunsurilor sunt conectate în timp real.' : 'Conectare la actualizările răspunsurilor…'}</small>
      </header>
      <section className="support-conversation" aria-label="Conversație de suport" aria-live="polite">
        {messages.length === 0 && <p className="support-empty">Scrie o întrebare pentru a începe.</p>}
        {messages.map((message) => (
          <div className="support-exchange" key={message.id}>
            <div className="support-bubble support-bubble--question"><strong>Tu</strong><p>{message.question}</p></div>
            <div className="support-bubble support-bubble--answer">
              <strong>{message.source === 'RULE' ? 'Răspuns rapid' : message.source === 'UNAVAILABLE' ? 'Serviciul de suport' : 'Asistent AI'}</strong>
              <p>{message.status === 'PENDING' ? 'Pregătesc răspunsul…' : message.answer}</p>
            </div>
          </div>
        ))}
      </section>
      <form className="support-form" onSubmit={submit}>
        <label htmlFor="support-question">Întrebarea ta</label>
        <textarea id="support-question" value={question} onChange={(event) => setQuestion(event.target.value)}
          minLength={2} maxLength={1000} rows={3} placeholder="De exemplu: unde văd consumul pe ore?" />
        <p>Nu introduce parole, numere de telefon sau alte date sensibile. Întrebările fără regulă sunt trimise către Gemini.</p>
        {error && <p role="alert" className="support-error">{error}</p>}
        <button className="button button--primary" type="submit" disabled={busy || question.trim().length < 2}>
          {busy ? 'Se trimite…' : 'Trimite întrebarea'}
        </button>
      </form>
    </div>
  )
}
