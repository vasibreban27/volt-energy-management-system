import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { get } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { useAuth } from '../auth/authContext'
import './support.css'

type Conversation = { id: string; clientId: string; clientName?: string | null; updatedAt: string }
type ChatMessage = { id: string; conversationId: string; senderId: string; senderRole: 'CLIENT' | 'ADMIN'; senderName?: string | null; clientMessageId: string; body: string; createdAt: string }
type Pending = { clientMessageId: string; conversationId: string | null; body: string }

function merge(current: ChatMessage[], incoming: ChatMessage[]) {
  const byId = new Map(current.map((item) => [item.id, item]))
  for (const item of incoming) byId.set(item.id, item)
  return [...byId.values()].sort((a, b) => a.createdAt.localeCompare(b.createdAt) || a.id.localeCompare(b.id)).slice(-100)
}

function senderLabel(message: ChatMessage, ownId: string | undefined) {
  const role = message.senderRole === 'ADMIN' ? 'Administrator' : 'Client'
  if (message.senderId === ownId) return `Tu · ${role}`
  return message.senderName ? `${message.senderName} · ${role}` : role
}

function conversationLabel(conversation: Conversation) {
  return conversation.clientName || `Client ${conversation.clientId.slice(0, 8)}`
}

export default function LiveChatPage() {
  const { user } = useAuth()
  const admin = user?.role === 'ADMIN'
  const [conversations, setConversations] = useState<Conversation[]>([])
  const [selected, setSelected] = useState<string | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [pending, setPending] = useState<Pending[]>([])
  const [draft, setDraft] = useState('')
  const [connected, setConnected] = useState(false)
  const [error, setError] = useState('')
  const socket = useRef<WebSocket | null>(null)
  const selectedRef = useRef(selected)
  useEffect(() => { selectedRef.current = selected }, [selected])

  useEffect(() => {
    if (!user?.id) return
    let active = true
    let retry: ReturnType<typeof setTimeout> | null = null
    let retryDelay = 1000
    async function loadConversations() {
      try {
        const list = await authenticatedRequest(() => get<Conversation[]>('/api/support/conversations'))
        if (!active) return
        setConversations(list)
        if (!admin && list[0]) setSelected(list[0].id)
      } catch { if (active) setError('Conversațiile nu au putut fi încărcate.') }
    }
    async function reloadSelected() {
      const id = selectedRef.current
      if (!id) return
      try {
        const history = await authenticatedRequest(() => get<ChatMessage[]>(`/api/support/conversations/${id}/messages`))
        if (active && selectedRef.current === id) {
          setMessages((items) => merge(items, history))
          setPending((items) => items.filter((item) => !history.some((saved) => saved.clientMessageId === item.clientMessageId)))
        }
      } catch { if (active) setError('Istoricul conversației nu a putut fi încărcat.') }
    }
    function connect() {
      if (!active || socket.current?.readyState === WebSocket.OPEN || socket.current?.readyState === WebSocket.CONNECTING) return
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const channel = new WebSocket(`${protocol}//${window.location.host}/ws/chat`)
      socket.current = channel
      channel.onopen = () => { if (active && socket.current === channel) {
        retryDelay = 1000
        setConnected(true); void loadConversations(); void reloadSelected()
      } }
      channel.onmessage = (event) => {
        if (!active || socket.current !== channel) return
        try {
          const data = JSON.parse(event.data) as { type: string; message?: ChatMessage; clientMessageId?: string }
          if (data.type === 'chat.error') {
            setError('Mesajul nu a putut fi trimis.')
            const failedId = data.clientMessageId
            if (!failedId) { setPending([]); return }
            // Drop only the rejected message and give its text back so it can be sent again.
            setPending((items) => {
              const failed = items.find((item) => item.clientMessageId === failedId)
              if (failed) setDraft((current) => current || failed.body)
              return items.filter((item) => item.clientMessageId !== failedId)
            })
            return
          }
          if (data.type !== 'chat.message' || !data.message?.id || !data.message?.conversationId) return
          const message = data.message
          setPending((items) => items.filter((item) => item.clientMessageId !== message.clientMessageId))
          if (!admin) setSelected((previous) => previous ?? message.conversationId)
          if (!admin || selectedRef.current === message.conversationId) setMessages((items) => merge(items, [message]))
          void loadConversations()
        } catch { /* Ignore malformed events. */ }
      }
      channel.onerror = () => channel.close()
      channel.onclose = () => {
        if (!active || socket.current !== channel) return
        socket.current = null
        setConnected(false)
        retry = setTimeout(connect, retryDelay * (0.8 + Math.random() * 0.4))
        retryDelay = Math.min(retryDelay * 2, 30_000)
      }
    }
    function resume(event: PageTransitionEvent) {
      if (!event.persisted || !active) return
      if (retry) clearTimeout(retry)
      retry = null
      if (socket.current) { socket.current.onclose = null; socket.current.close(); socket.current = null }
      setConnected(false)
      void loadConversations()
      void reloadSelected()
      connect()
    }
    void loadConversations()
    connect()
    window.addEventListener('pageshow', resume)
    return () => { active = false; window.removeEventListener('pageshow', resume); if (retry) clearTimeout(retry); socket.current?.close(); socket.current = null }
  }, [admin, user?.id])

  useEffect(() => {
    if (!selected) return
    let active = true
    void authenticatedRequest(() => get<ChatMessage[]>(`/api/support/conversations/${selected}/messages`))
      .then((history) => { if (active) setMessages((items) => merge(items, history)) })
      .catch(() => { if (active) setError('Istoricul conversației nu a putut fi încărcat.') })
    return () => { active = false }
  }, [selected])

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const body = draft.trim()
    if (!body || body.length > 2000 || !connected || !socket.current || (admin && !selected)) return
    const clientMessageId = crypto.randomUUID()
    setPending((items) => [...items, { clientMessageId, conversationId: selected, body }])
    setDraft('')
    setError('')
    try {
      socket.current.send(JSON.stringify({ type: 'chat.send', conversationId: selected, clientMessageId, body }))
    } catch {
      setPending((items) => items.filter((item) => item.clientMessageId !== clientMessageId))
      setDraft(body)
      setError('Conexiunea a fost întreruptă. Încearcă din nou.')
    }
  }

  return (
    <div className="support-page">
      <header className="support-header">
        <h1>{admin ? 'Conversații cu clienții' : 'Chat cu administratorul'}</h1>
        <small aria-live="polite">{connected ? 'Conectat în timp real' : 'Se reconectează…'}</small>
      </header>
      {admin && <nav className="chat-list" aria-label="Conversații">
        {conversations.length === 0 && <p>Nu există conversații încă.</p>}
        {conversations.map((conversation) => <button key={conversation.id} type="button"
          className={selected === conversation.id ? 'chat-selected' : ''}
          aria-pressed={selected === conversation.id}
          onClick={() => {
            if (selected === conversation.id) return
            selectedRef.current = conversation.id
            setMessages([])
            setSelected(conversation.id)
          }}>
          {conversationLabel(conversation)} · {new Date(conversation.updatedAt).toLocaleString('ro-RO')}
        </button>)}
      </nav>}
      <section className="support-conversation" aria-label="Mesaje chat" aria-live="polite">
        {messages.length === 0 && pending.length === 0 && <p className="support-empty">{admin ? 'Alege o conversație.' : 'Trimite primul mesaj administratorului.'}</p>}
        {messages.map((message) => <div key={message.id} className={`support-bubble ${message.senderId === user?.id ? 'support-bubble--question' : 'support-bubble--answer'}`}>
          <strong>{senderLabel(message, user?.id)}</strong><p>{message.body}</p>
        </div>)}
        {pending.filter((message) => message.conversationId === selected).map((message) => <div key={message.clientMessageId} className="support-bubble support-bubble--question">
          <strong>Tu · {admin ? 'Administrator' : 'Client'} · se trimite…</strong><p>{message.body}</p>
        </div>)}
      </section>
      <form className="support-form" onSubmit={submit}>
        <label htmlFor="chat-message">Mesaj</label>
        <textarea id="chat-message" value={draft} onChange={(event) => setDraft(event.target.value)} maxLength={2000} rows={3} />
        {error && <p role="alert" className="support-error">{error}</p>}
        <button className="button button--primary" type="submit" disabled={!connected || !draft.trim() || Boolean(admin && !selected)}>Trimite prin WebSocket</button>
      </form>
    </div>
  )
}
