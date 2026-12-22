import { useState } from 'react'
import { AnalysisView } from './AnalysisView'
import { createAnalysis, MAX_LOG_LENGTH, RUN_URL_PATTERN, type Analysis } from './api'
import { EXAMPLES } from './examples'
import { RecentAnalyses } from './RecentAnalyses'

export function SubmitPage() {
  const [log, setLog] = useState('')
  const [runUrl, setRunUrl] = useState('')
  const [analysis, setAnalysis] = useState<Analysis | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const tooLong = log.length > MAX_LOG_LENGTH

  async function analyze() {
    setBusy(true)
    setError('')
    setAnalysis(null)
    try {
      setAnalysis(await createAnalysis(log, runUrl.trim() || null))
      // The next log is probably from another run.
      setRunUrl('')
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
      <p className="note">Results are visible to anyone who opens this site. Do not paste logs that contain secrets.</p>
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
        <label className="run">
          Link to the GitHub run (optional)
          <input
            type="url"
            maxLength={500}
            pattern={RUN_URL_PATTERN}
            title="A link like https://github.com/owner/repository/actions/runs/123"
            placeholder="https://github.com/owner/repository/actions/runs/123"
            value={runUrl}
            onChange={(event) => setRunUrl(event.target.value)}
          />
        </label>
        <button disabled={busy || tooLong || log.trim() === ''}>{busy ? 'Analyzing...' : 'Analyze'}</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {analysis && <AnalysisView analysis={analysis} />}
      {/* A new key makes React load the list again after each new analysis. */}
      <RecentAnalyses key={analysis?.id} />
    </>
  )
}
