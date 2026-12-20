import { useEffect, useState } from 'react'

/** Calls load once when the page opens. data is null until it has arrived. */
export function useLoad<T>(load: () => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState('')
  // load is a new function on every render, so keep the first one.
  const [firstLoad] = useState(() => load)

  useEffect(() => {
    let closed = false
    firstLoad().then(
      (result) => {
        if (!closed) setData(result)
      },
      (e: unknown) => {
        if (!closed) setError(e instanceof Error ? e.message : String(e))
      },
    )
    return () => {
      closed = true
    }
  }, [firstLoad])

  return { data, error }
}
