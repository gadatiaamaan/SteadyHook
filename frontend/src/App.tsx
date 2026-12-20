import { useCallback, useState } from 'react'
import type { Api } from './api/api'
import { ApiError } from './api/serverApi'
import { Deliveries } from './components/Deliveries'
import { Endpoints } from './components/Endpoints'
import { Footer } from './components/Footer'
import { Header } from './components/Header'
import { HowItWorks } from './components/HowItWorks'
import { SignIn } from './components/SignIn'
import { ThroughputChart } from './components/ThroughputChart'
import { Totals } from './components/Totals'
import { TryIt } from './components/TryIt'
import { usePolling } from './usePolling'

const REFRESH_MS = 1000

interface AppProps {
  api: Api
  isDemo: boolean
}

export function App({ api, isDemo }: AppProps) {
  const overview = usePolling(api.overview, REFRESH_MS)
  const receiver = usePolling(api.receiver, REFRESH_MS)
  const [problem, setProblem] = useState<string>()
  const refreshOverview = overview.refresh
  const refreshReceiver = receiver.refresh

  /** Runs an action, shows any problem with it, and updates the page right away. */
  const perform = useCallback(
    async (action: () => Promise<unknown>) => {
      try {
        setProblem(undefined)
        await action()
      } catch (error) {
        setProblem((error as Error).message)
      }
      await Promise.all([refreshOverview(), refreshReceiver()])
    },
    [refreshOverview, refreshReceiver],
  )

  if (overview.error instanceof ApiError && overview.error.status === 401) {
    return <SignIn onSaved={refreshOverview} />
  }

  return (
    <>
      <Header isDemo={isDemo} />
      <main className="page">
        {(problem || overview.error) && (
          <p className="notice notice-problem" role="alert">
            {problem ?? `The server can't be reached: ${overview.error?.message}`}
          </p>
        )}
        {overview.data && (
          <>
            {receiver.data && (
              <TryIt api={api} overview={overview.data} receiver={receiver.data} isDemo={isDemo} perform={perform} />
            )}
            <section className="panel" aria-labelledby="live-heading">
              <h2 id="live-heading">Live deliveries</h2>
              <Totals totals={overview.data.totals} />
              <ThroughputChart perSecond={overview.data.deliveredPerSecond} />
            </section>
            <Endpoints api={api} endpoints={overview.data.endpoints} receiver={receiver.data ?? null} perform={perform} />
            <Deliveries api={api} failedCount={overview.data.totals.failed} perform={perform} />
          </>
        )}
        <HowItWorks />
      </main>
      <Footer />
    </>
  )
}
