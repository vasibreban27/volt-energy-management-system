import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import NotificationsOutlined from '@mui/icons-material/NotificationsOutlined'
import WarningAmberRounded from '@mui/icons-material/WarningAmberRounded'
import { get } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { useAuth } from '../auth/authContext'
import { formatEnergy } from '../consumption/format'
import { devicesApi } from '../devices/devicesApi'
import './alerts.css'

interface Alert {
  id: string
  deviceId: string
  hourStart: string
  energyKwh: number
  thresholdKwh: number
  createdAt: string
}

function isAlert(value: unknown): value is Alert {
  if (!value || typeof value !== 'object') return false
  const alert = value as Partial<Alert>
  return typeof alert.id === 'string' && typeof alert.deviceId === 'string'
    && typeof alert.hourStart === 'string' && typeof alert.createdAt === 'string'
    && typeof alert.energyKwh === 'number' && Number.isFinite(alert.energyKwh)
    && typeof alert.thresholdKwh === 'number' && Number.isFinite(alert.thresholdKwh)
}

function mergeAlerts(current: Alert[], incoming: Alert[]) {
  const byId = new Map(current.map((alert) => [alert.id, alert]))
  incoming.forEach((alert) => byId.set(alert.id, alert))
  return [...byId.values()].sort((a, b) => b.createdAt.localeCompare(a.createdAt)).slice(0, 50)
}

function readStorageKey(userId: string) {
  return `volt:read-alerts:${userId}`
}

function loadReadIds(userId: string | null): string[] {
  if (!userId) return []
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(readStorageKey(userId)) ?? '[]')
    return Array.isArray(stored) ? stored.filter((id): id is string => typeof id === 'string') : []
  } catch {
    return []
  }
}

export default function AlertsPanel() {
  const { user } = useAuth()
  if (user?.role !== 'CLIENT' && user?.role !== 'ADMIN') return null
  return <Notifications key={user.id} userId={user.id} admin={user.role === 'ADMIN'} />
}

function Notifications({ userId, admin }: { userId: string; admin: boolean }) {
  const [alerts, setAlerts] = useState<Alert[]>([])
  const [deviceNames, setDeviceNames] = useState<Record<string, string>>({})
  const [readIds, setReadIds] = useState<string[]>(() => loadReadIds(userId))
  const [open, setOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const unreadCount = alerts.filter((alert) => !readIds.includes(alert.id)).length

  useEffect(() => {
    let active = true
    let socket: WebSocket | null = null
    let retry: ReturnType<typeof setTimeout> | null = null
    let retryDelay = 1000

    async function loadHistory() {
      try {
        const history = await authenticatedRequest(() => get<unknown>('/api/consumption/alerts'))
        if (active && Array.isArray(history)) {
          setAlerts((current) => mergeAlerts(current, history.filter(isAlert)))
        }
      } catch {
        // The socket will still deliver new alerts; the next connection retries history.
      }
    }

    function connect() {
      if (!active || socket?.readyState === WebSocket.OPEN || socket?.readyState === WebSocket.CONNECTING) return
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const channel = new WebSocket(`${protocol}//${window.location.host}/ws/alerts`)
      socket = channel
      channel.onopen = () => { if (active && socket === channel) { retryDelay = 1000; void loadHistory() } }
      channel.onmessage = (message) => {
        if (!active || socket !== channel) return
        try {
          const event: unknown = JSON.parse(message.data)
          if (event && typeof event === 'object'
            && (event as { type?: string }).type === 'OVERCONSUMPTION'
            && (admin || (event as { userId?: string }).userId === userId)
            && isAlert(event)) setAlerts((current) => mergeAlerts(current, [event]))
        } catch {
          // Ignore malformed events without interrupting the connection.
        }
      }
      channel.onerror = () => channel.close()
      channel.onclose = () => {
        if (!active || socket !== channel) return
        socket = null
        retry = setTimeout(connect, retryDelay * (0.8 + Math.random() * 0.4))
        retryDelay = Math.min(retryDelay * 2, 30_000)
      }
    }

    function resume(event: PageTransitionEvent) {
      if (!event.persisted || !active) return
      if (retry) clearTimeout(retry)
      retry = null
      if (socket) { socket.onclose = null; socket.close(); socket = null }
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
  }, [userId, admin])

  useEffect(() => {
    // Loaded once per opening of the menu; a deleted device simply keeps its short id.
    if (!open) return
    let active = true
    devicesApi.list(0, 100, 'name,asc', admin ? undefined : userId)
      .then((page) => {
        if (!active) return
        setDeviceNames((current) => ({
          ...current,
          ...Object.fromEntries(page.content.map((device) => [device.id, device.name])),
        }))
      })
      .catch(() => { /* Names are optional; the alert still links to its device. */ })
    return () => { active = false }
  }, [open, admin, userId])

  useEffect(() => {
    if (!open) return
    function closeOutside(event: PointerEvent) {
      if (!menuRef.current?.contains(event.target as Node)) setOpen(false)
    }
    function closeEscape(event: KeyboardEvent) {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', closeOutside)
    document.addEventListener('keydown', closeEscape)
    return () => {
      document.removeEventListener('pointerdown', closeOutside)
      document.removeEventListener('keydown', closeEscape)
    }
  }, [open])

  function toggleMenu() {
    if (!open) {
      const ids = [...new Set([...readIds, ...alerts.map((alert) => alert.id)])].slice(-200)
      setReadIds(ids)
      try { localStorage.setItem(readStorageKey(userId), JSON.stringify(ids)) } catch { /* Storage is optional. */ }
    }
    setOpen((current) => !current)
  }

  return (
    <div className="notifications" ref={menuRef}>
      <button
        type="button"
        className={`notifications-trigger${unreadCount ? ' notifications-trigger--unread' : ''}`}
        aria-label={unreadCount ? `Notificări, ${unreadCount} necitite` : 'Notificări'}
        aria-expanded={open}
        aria-controls="notifications-menu"
        onClick={toggleMenu}
      >
        <NotificationsOutlined aria-hidden="true" />
        {unreadCount > 0 && <span className="notifications-badge" aria-hidden="true">{unreadCount > 9 ? '9+' : unreadCount}</span>}
      </button>
      {open && (
        <section id="notifications-menu" className="notifications-menu" aria-label="Notificări de consum">
          <div className="notifications-heading">
            <strong>Notificări</strong>
            <span>{alerts.length} recente</span>
          </div>
          {alerts.length === 0 ? (
            <p className="notifications-empty">
              {admin ? 'Nu există notificări de consum pentru clienți.' : 'Nu ai notificări de consum.'}
            </p>
          ) : (
            <div className="notifications-list">
              {alerts.map((alert) => (
                <div className="notification-item" key={alert.id}>
                  <WarningAmberRounded aria-hidden="true" />
                  <div>
                    <strong>
                      Prag depășit · {deviceNames[alert.deviceId] ?? `Dispozitiv ${alert.deviceId.slice(0, 8)}`}
                    </strong>
                    <p>
                      Consum de {formatEnergy(alert.energyKwh)} kWh peste pragul de{' '}
                      {formatEnergy(alert.thresholdKwh)} kWh/oră, pentru ora{' '}
                      {new Date(alert.hourStart).toLocaleString('ro-RO', { timeZone: 'UTC', dateStyle: 'short', timeStyle: 'short' })} UTC.
                    </p>
                    <Link to={`/consumption?deviceId=${encodeURIComponent(alert.deviceId)}`} onClick={() => setOpen(false)}>
                      Vezi consumul
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  )
}
