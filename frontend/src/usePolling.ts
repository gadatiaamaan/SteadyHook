import { useCallback, useEffect, useState } from 'react'

/**
 * Loads something now and then again on a schedule. Each load waits for the one before it, and hidden tabs rest.
 * Pass a stable function (from useCallback), because a new one starts over.
 */
export function usePolling<T>(load: () => Promise<T>, everyMs: number) {
  const [data, setData] = useState<T>()
  const [error, setError] = useState<Error>()

  const refresh = useCallback(async () => {
    try {
      setData(await load())
      setError(undefined)
    } catch (problem) {
      setError(problem as Error)
    }
  }, [load])

  useEffect(() => {
    let stopped = false
    let timer: number

    async function run() {
      if (!document.hidden) {
        try {
          const loaded = await load()
          if (!stopped) {
            setData(loaded)
            setError(undefined)
          }
        } catch (problem) {
          if (!stopped) setError(problem as Error)
        }
      }
      if (!stopped) timer = window.setTimeout(run, everyMs)
    }

    run()
    return () => {
      stopped = true
      window.clearTimeout(timer)
    }
  }, [load, everyMs])

  return { data, error, refresh }
}
