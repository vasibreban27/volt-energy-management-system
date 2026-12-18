import type { ReactNode } from 'react'
import BoltRounded from '@mui/icons-material/BoltRounded'
import EnergySavingsLeafOutlined from '@mui/icons-material/EnergySavingsLeafOutlined'
import InsightsOutlined from '@mui/icons-material/InsightsOutlined'
import ShieldOutlined from '@mui/icons-material/ShieldOutlined'
import Brand from '../../../components/Brand'

export default function AuthLayout({
  children,
  register = false,
}: {
  children: ReactNode
  register?: boolean
}) {
  return (
    <div className={`auth-page${register ? ' auth-page--register' : ''}`}>
      <div className="auth-shell">
        <header className="auth-header">
          <Brand />
          <span className="header-caption">
            Un pas spre un consum mai conștient.
          </span>
        </header>
        <main className="auth-main">
          <section className="auth-story" aria-labelledby="story-heading">
            <span className="eyebrow-pill">
              <span className="status-dot" /> ENERGIE MAI INTELIGENTĂ
            </span>
            <h1 id="story-heading">
              Mai mult control.
              <br />
              Mai puțină <span>energie.</span>
            </h1>
            <p className="story-description">
              Energia casei tale, într-un singur loc.
              <br /> Conectează-te la un mod mai simplu de a o gestiona.
            </p>
            <div className="story-visual">
              <img
                className="energy-home"
                src="/images/energy-home-1024.webp"
                srcSet="/images/energy-home-640.webp 640w, /images/energy-home-1024.webp 1024w"
                sizes="(max-width: 700px) 90vw, 500px"
                alt="Ilustrație a unei case inteligente cu panouri solare și stocare de energie"
                width="1024"
                height="1024"
                fetchPriority="high"
              />
              <div className="visual-note">
                <span>
                  <BoltRounded />
                </span>
                <div>
                  <strong>Conectat la viitor</strong>
                  <small>Gândit pentru energia ta.</small>
                </div>
              </div>
            </div>
            <div className="story-benefits">
              <span>
                <InsightsOutlined /> Mai multă vizibilitate
              </span>
              <span>
                <EnergySavingsLeafOutlined /> Alegeri mai bune
              </span>
              <span>
                <ShieldOutlined /> Acces sigur
              </span>
            </div>
          </section>
          <section
            className="auth-form-section"
            aria-label={register ? 'Înregistrare' : 'Autentificare'}
          >
            {children}
            <p className="secure-note">
              <ShieldOutlined /> Sesiune protejată. Tu deții controlul.
            </p>
          </section>
        </main>
        <footer className="auth-footer">
          <span>
            © {new Date().getFullYear()} Volt. Energy Management System.
          </span>
          <span>
            <span className="status-dot" /> Energie gestionată cu grijă.
          </span>
        </footer>
      </div>
    </div>
  )
}
