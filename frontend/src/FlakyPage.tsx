import { getFlaky } from './api'
import { useLoad } from './useLoad'

function times(n: number) {
  return n === 1 ? '1 time' : `${n} times`
}

function runs(n: number) {
  return n === 1 ? '1 run' : `${n} runs`
}

export function FlakyPage() {
  const { data, error } = useLoad(getFlaky)
  return (
    <>
      <h1>Flaky tests</h1>
      <p>
        A test is flaky when it failed and then passed on a re-run of the same job on the same commit. Only test
        failures count, not network or setup failures. Found by a fixed rule; a flaky test can still hide a real bug.
        History starts on 24 December 2026, when Redtrace began recording passed jobs.
      </p>
      {error && <p role="alert">{error}</p>}
      {!data && !error && <p>Loading...</p>}
      {data && (
        <>
          <h2>Failed, then passed on re-run</h2>
          {data.flaky.length === 0 ? (
            <p>No flaky test found yet.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Test</th>
                  <th>Repository</th>
                  <th>Result</th>
                  <th>Last seen</th>
                </tr>
              </thead>
              <tbody>
                {data.flaky.map((f) => (
                  <tr key={f.repo + ' ' + f.test}>
                    <td>
                      <code>{f.test}</code>
                    </td>
                    <td>{f.repo}</td>
                    <td>
                      failed {times(f.failedThenPassed)}, passed on re-run ({runs(f.runs)})
                    </td>
                    <td>
                      <a href={f.lastRunUrl}>{new Date(f.lastSeen).toLocaleString()}</a>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <h2>Consistent failures</h2>
          <p>Tests that failed in every attempt of a re-run job that never passed. These are not flaky.</p>
          {data.consistent.length === 0 ? (
            <p>No consistent failure found yet.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Test</th>
                  <th>Repository</th>
                  <th>Result</th>
                  <th>Last seen</th>
                </tr>
              </thead>
              <tbody>
                {data.consistent.map((c) => (
                  <tr key={c.repo + ' ' + c.test}>
                    <td>
                      <code>{c.test}</code>
                    </td>
                    <td>{c.repo}</td>
                    <td>
                      failed every attempt ({c.failedAttempts} attempts, {runs(c.runs)})
                    </td>
                    <td>
                      <a href={c.lastRunUrl}>{new Date(c.lastSeen).toLocaleString()}</a>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </>
      )}
    </>
  )
}
