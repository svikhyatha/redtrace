/** Same fields as AnalysisResponse in the backend. */
export type Analysis = {
  id: number
  createdAt: string
  failureClass: string
  alsoMatched: string[]
  evidence: string[]
  fingerprint: string | null
  failingStep: string | null
}

/** Same limit as AnalysisRequest in the backend. */
export const MAX_LOG_LENGTH = 1_000_000

export async function createAnalysis(log: string): Promise<Analysis> {
  const response = await fetch('/api/analyses', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ log }),
  })
  if (!response.ok) {
    const hint = response.status >= 500 ? ' Is it running?' : ''
    throw new Error(`The backend answered with status ${response.status}.${hint}`)
  }
  return response.json()
}
