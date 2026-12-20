import { GITHUB_URL, PORTFOLIO_URL } from '../links'

export function Footer() {
  return (
    <footer className="footer">
      <p>
        Built by <a href={PORTFOLIO_URL}>Amaan Gadatia</a>. Free and open source on <a href={GITHUB_URL}>GitHub</a>.
      </p>
    </footer>
  )
}
