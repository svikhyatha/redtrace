import { getAnalyses } from './api'
import { useLoad } from './useLoad'

const SHOWN = 10

/** The newest analyses, each with a link to its page. */
export function RecentAnalyses() {
  const { data, error } = useLoad(getAnalyses)
  return (
    <section>
      <h2>Recent analyses</h2>
      {error && <p role="alert">{error}</p>}
      {!data && !error && <p>Loading...</p>}
      {data?.length === 0 && <p>Nothing has been analyzed yet.</p>}
      <ul className="recent">
        {data?.slice(0, SHOWN).map((analysis) => (
          <li key={analysis.id}>
            <a href={`#/analyses/${analysis.id}`}>
              #{analysis.id} {analysis.failureClass}
            </a>{' '}
            <time dateTime={analysis.createdAt}>{new Date(analysis.createdAt).toLocaleString()}</time>
            <code>{analysis.evidence[0] ?? 'No evidence'}</code>
          </li>
        ))}
      </ul>
    </section>
  )
}
