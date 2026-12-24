import { useEffect, useState } from 'react'
import { DetailPage } from './DetailPage'
import { FlakyPage } from './FlakyPage'
import { GroupsPage } from './GroupsPage'
import { SubmitPage } from './SubmitPage'

/** The part of the address after #. It decides which page is shown. */
function useHash() {
  const [hash, setHash] = useState(window.location.hash)
  useEffect(() => {
    const update = () => setHash(window.location.hash)
    window.addEventListener('hashchange', update)
    return () => window.removeEventListener('hashchange', update)
  }, [])
  return hash
}

function page(hash: string) {
  const id = /^#\/analyses\/(\d+)$/.exec(hash)?.[1]
  if (id) return <DetailPage key={id} id={id} />
  if (hash === '#/groups') return <GroupsPage />
  if (hash === '#/flaky') return <FlakyPage />
  if (hash === '' || hash === '#/') return <SubmitPage />
  return <p>Page not found.</p>
}

export default function App() {
  const hash = useHash()
  return (
    <>
      <nav>
        <strong>Redtrace</strong>
        <a href="#/">Analyze a log</a>
        <a href="#/groups">Recurring failures</a>
        <a href="#/flaky">Flaky tests</a>
      </nav>
      <main>{page(hash)}</main>
    </>
  )
}
