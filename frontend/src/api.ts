/** Same fields as AnalysisResponse in the backend. */
export type Analysis = {
  id: number
  createdAt: string
  failureClass: string
  alsoMatched: string[]
  evidence: string[]
  fingerprint: string | null
  failingStep: string | null
  runUrl: string | null
}

/** Same fields as GroupResponse in the backend. */
export type Group = {
  fingerprint: string
  count: number
  firstSeen: string
  lastSeen: string
  latestId: number
  failureClass: string
  evidence: string[]
}

/** Same fields as FlakyTest in the backend (D-074). */
export type FlakyTest = {
  repo: string
  test: string
  failedThenPassed: number
  runs: number
  lastSeen: string
  lastRunUrl: string
}

/** Same fields as ConsistentFailure in the backend. */
export type ConsistentFailure = {
  repo: string
  test: string
  runs: number
  failedAttempts: number
  lastSeen: string
  lastRunUrl: string
}

/** Same fields as FlakyReport in the backend. */
export type FlakyReport = {
  flaky: FlakyTest[]
  consistent: ConsistentFailure[]
}

/** Same limit as AnalysisRequest in the backend. */
export const MAX_LOG_LENGTH = 1_000_000

/** Same rule as AnalysisRequest in the backend, as an HTML pattern. */
export const RUN_URL_PATTERN = String.raw`https:\/\/github\.com\/[\w.\-]+\/[\w.\-]+\/actions\/runs\/\d+([\/?#].*)?`

async function call<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(path, options)
  if (response.status === 404) {
    throw new Error('Not found.')
  }
  if (response.status === 429) {
    throw new Error('Too many analyses from here. Wait a minute and try again.')
  }
  if (!response.ok) {
    const hint = response.status >= 500 ? ' Is it running?' : ''
    throw new Error(`The backend answered with status ${response.status}.${hint}`)
  }
  return response.json()
}

export function createAnalysis(log: string, runUrl: string | null) {
  return call<Analysis>('/analyses', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ log, runUrl }),
  })
}

export function getAnalysis(id: string) {
  return call<Analysis>(`/analyses/${id}`)
}

/** Newest first. */
export function getAnalyses() {
  return call<Analysis[]>('/analyses')
}

export function getGroups() {
  return call<Group[]>('/groups')
}

export function getFlaky() {
  return call<FlakyReport>('/flaky')
}
