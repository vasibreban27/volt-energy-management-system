import BoltRounded from '@mui/icons-material/BoltRounded'

export default function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <div className={`brand${compact ? ' brand--compact' : ''}`} aria-label="Volt Energy Management">
      <span className="brand-icon"><BoltRounded /></span>
      <span className="brand-name">volt<span className="brand-period">.</span></span>
      {!compact && <span className="brand-descriptor">ENERGY<br />MANAGEMENT</span>}
    </div>
  )
}
