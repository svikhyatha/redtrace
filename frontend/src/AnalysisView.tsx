import type { Analysis } from './api'

/** Shows one analysis. */
export function AnalysisView({ analysis }: { analysis: Analysis }) {
  const unknown = analysis.failureClass === 'UNKNOWN'
  return (
    <section>
      <h2>{analysis.failureClass}</h2>
      {unknown && <p>No rule matched this log. These are the last lines before the failure.</p>}
      <h3>Evidence</h3>
      <pre>{analysis.evidence.join('\n') || 'None'}</pre>
      <dl>
        <dt>Failing step</dt>
        <dd>{analysis.failingStep ?? 'Not found'}</dd>
        {analysis.alsoMatched.length > 0 && (
          <>
            <dt>Also matched</dt>
            <dd>{analysis.alsoMatched.join(', ')}</dd>
          </>
        )}
        {analysis.runUrl && (
          <>
            <dt>GitHub run</dt>
            <dd>
              <a href={analysis.runUrl}>{analysis.runUrl.replace('https://github.com/', '')}</a>
            </dd>
          </>
        )}
        <dt>Fingerprint</dt>
        <dd>
          <code>{analysis.fingerprint ?? 'None'}</code>
        </dd>
        <dt>Saved as</dt>
        <dd>
          <a href={`#/analyses/${analysis.id}`}>#{analysis.id}</a>, {new Date(analysis.createdAt).toLocaleString()}
        </dd>
      </dl>
    </section>
  )
}
