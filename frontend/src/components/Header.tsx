import { GITHUB_URL } from '../links'

export function Header({ isDemo }: { isDemo: boolean }) {
  return (
    <header className="header">
      <div className="header-bar">
        <span className="logo">
          <img src="/favicon.svg" alt="" width="28" height="28" />
          SteadyHook
        </span>
        <nav aria-label="Links">
          <a href="#how-it-works">How it works</a>
          <a href={GITHUB_URL}>Source code</a>
        </nav>
      </div>
      <div className="intro">
        <h1>Every message arrives, even when the other app is down.</h1>
        <p>
          Apps tell each other about new events by sending messages called webhooks. When the receiving app breaks,
          those messages are often lost. SteadyHook holds on to them and keeps trying until they arrive.
        </p>
        {isDemo && (
          <p className="demo-note">
            This demo is a simulation that runs in your browser, using the same delivery rules as the real server. The
            server is built with Java, Spring Boot, Kafka, and PostgreSQL, and you can{' '}
            <a href={`${GITHUB_URL}#quick-start`}>run it for free</a>.
          </p>
        )}
      </div>
    </header>
  )
}
