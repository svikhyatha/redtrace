import { useState } from 'react'
import { AnalysisView } from './AnalysisView'
import { createAnalysis, MAX_LOG_LENGTH, type Analysis } from './api'
import { EXAMPLES } from './examples'
import { RecentAnalyses } from './RecentAnalyses'

export function SubmitPage() {
  const [log, setLog] = useState('')
  const [analysis, setAnalysis] = useState<Analysis | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const tooLong = log.length > MAX_LOG_LENGTH

  async function analyze() {
    setBusy(true)
    setError('')
    setAnalysis(null)
    try {
      setAnalysis(await createAnalysis(log))
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <h1>Analyze a log</h1>
      <p>Paste the log of one failed GitHub Actions job, or choose a log file.</p>
      <form
        onSubmit={(event) => {
          event.preventDefault()
          void analyze()
        }}
      >
        <input
          type="file"
          accept=".txt,.log"
          aria-label="Log file"
          onChange={async (event) => {
            const file = event.target.files?.[0]
            if (file) setLog(await file.text())
          }}
        />
        <div className="examples">
          <span>Or try a made-up example:</span>
          {EXAMPLES.map((example) => (
            <button key={example.name} type="button" onClick={() => setLog(example.log)}>
              {example.name}
            </button>
          ))}
        </div>
        <textarea
          aria-label="Log text"
          rows={14}
          spellCheck={false}
          value={log}
          onChange={(event) => setLog(event.target.value)}
        />
        {tooLong && (
          <p role="alert">This log is too long. The limit is {MAX_LOG_LENGTH.toLocaleString()} characters.</p>
        )}
        <button disabled={busy || tooLong || log.trim() === ''}>{busy ? 'Analyzing...' : 'Analyze'}</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {analysis && <AnalysisView analysis={analysis} />}
      {/* A new key makes React load the list again after each new analysis. */}
      <RecentAnalyses key={analysis?.id} />
    </>
  )
}
