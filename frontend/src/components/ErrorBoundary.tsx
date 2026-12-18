import { Component } from 'react'
import type { ErrorInfo, ReactNode } from 'react'

interface State {
  failed: boolean
}

/** Shows a recovery screen instead of a blank page when rendering throws. */
export default class ErrorBoundary extends Component<{ children: ReactNode }, State> {
  state: State = { failed: false }

  static getDerivedStateFromError(): State {
    return { failed: true }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Unhandled render error', error, info.componentStack)
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <main className="session-screen">
        <div className="session-error" role="alert">
          <h1>A apărut o problemă neașteptată.</h1>
          <p>Pagina nu a putut fi afișată. Reîncarcă pagina pentru a continua.</p>
          <button className="button button--primary" onClick={() => window.location.reload()}>
            Reîncarcă pagina
          </button>
        </div>
      </main>
    )
  }
}
