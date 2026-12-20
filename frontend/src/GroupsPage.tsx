import { getGroups } from './api'
import { useLoad } from './useLoad'

export function GroupsPage() {
  const { data, error } = useLoad(getGroups)
  const recurring = data?.filter((group) => group.count >= 2)
  return (
    <>
      <h1>Recurring failures</h1>
      <p>
        Failures with the same fingerprint, seen at least twice. One GitHub run counts once. A log sent without a run
        link counts every time.
      </p>
      {error && <p role="alert">{error}</p>}
      {!data && !error && <p>Loading...</p>}
      {recurring?.length === 0 && <p>No failure has been seen twice yet.</p>}
      {recurring?.map((group) => (
        <section key={group.fingerprint}>
          <h2>
            {group.failureClass}, seen {group.count} times
          </h2>
          <pre>{group.evidence.join('\n')}</pre>
          <p>
            First seen {new Date(group.firstSeen).toLocaleString()}, last seen{' '}
            {new Date(group.lastSeen).toLocaleString()}.{' '}
            <a href={`#/analyses/${group.latestId}`}>Open the latest analysis</a>
          </p>
        </section>
      ))}
    </>
  )
}
