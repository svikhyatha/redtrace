// @vitest-environment jsdom
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import App from './App'
import { MAX_LOG_LENGTH, type Analysis, type FlakyReport, type Group } from './api'
import contract from './contract.json'

// The JSON that the backend's ContractTest checks against the real controllers.
// The types here make `npm run build` fail if api.ts expects a field that is not in it.
const agreed: { request: { log: string; runUrl: string }; analysis: Analysis; group: Group; flaky: FlakyReport } =
  contract

// A small fake backend. Each test fills these, and fetch answers from them.
let analyses: Analysis[]
let groups: Group[]
let flaky: FlakyReport
let failWith: number | null

function analysis(id: number, changes: Partial<Analysis> = {}): Analysis {
  return {
    ...agreed.analysis,
    id,
    alsoMatched: [],
    evidence: [`evidence ${id}`],
    fingerprint: `print-${id}`,
    runUrl: null,
    ...changes,
  }
}

function group(count: number, evidence: string): Group {
  return {
    ...agreed.group,
    fingerprint: evidence,
    count,
    evidence: [evidence],
  }
}

async function fakeFetch(path: string, options?: RequestInit) {
  if (failWith) return new Response('', { status: failWith })
  if (path === '/groups') return Response.json(groups)
  if (path === '/flaky') return Response.json(flaky)
  if (path === '/analyses' && options?.method === 'POST') {
    const body = JSON.parse(String(options.body))
    expect(Object.keys(body)).toEqual(Object.keys(agreed.request))
    const { log, runUrl } = body
    const created = analysis(analyses.length + 1, { evidence: [log], runUrl })
    analyses = [created, ...analyses]
    return Response.json(created, { status: 201 })
  }
  if (path === '/analyses') return Response.json(analyses)
  const found = analyses.find((a) => path === `/analyses/${a.id}`)
  return found ? Response.json(found) : new Response('', { status: 404 })
}

function open(hash: string) {
  window.location.hash = hash
  render(<App />)
}

const analyzeButton = () => screen.getByRole<HTMLButtonElement>('button', { name: 'Analyze' })
const logBox = () => screen.getByLabelText<HTMLTextAreaElement>('Log text')

beforeEach(() => {
  analyses = []
  groups = []
  flaky = { flaky: [], consistent: [] }
  failWith = null
  vi.stubGlobal('fetch', vi.fn(fakeFetch))
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

test('analyzing a log shows the result and adds it to the recent list', async () => {
  open('#/')
  await screen.findByText('Nothing has been analyzed yet.')
  await userEvent.type(logBox(), 'some log')
  await userEvent.click(analyzeButton())

  await screen.findByRole('heading', { name: 'INFRA_NETWORK' })
  const recent = await screen.findByRole('link', { name: '#1 INFRA_NETWORK' })
  expect(recent.getAttribute('href')).toBe('#/analyses/1')
  expect(screen.getAllByText('some log', { selector: 'pre' })).toHaveLength(1)
})

test('the run link is sent, shown, and cleared for the next log', async () => {
  open('#/')
  const runBox = screen.getByLabelText<HTMLInputElement>(/Link to the GitHub run/)
  await userEvent.type(logBox(), 'some log')
  await userEvent.type(runBox, 'https://example.com/a/b/actions/runs/1')
  await userEvent.click(analyzeButton())
  expect(analyses).toHaveLength(0)

  await userEvent.clear(runBox)
  await userEvent.type(runBox, agreed.request.runUrl)
  await userEvent.click(analyzeButton())
  const link = await screen.findByRole('link', { name: 'some-org/some-repo/actions/runs/123' })
  expect(link.getAttribute('href')).toBe(agreed.request.runUrl)
  expect(runBox.value).toBe('')

  await userEvent.click(analyzeButton())
  await screen.findByRole('link', { name: '#2 INFRA_NETWORK' })
  expect(analyses[0].runUrl).toBeNull()
})

test('a chosen file fills the text box', async () => {
  open('#/')
  await userEvent.upload(screen.getByLabelText('Log file'), new File(['from a file'], 'job.log'))
  await waitFor(() => expect(logBox().value).toBe('from a file'))
})

test('an example fills the text box and does not send it', async () => {
  open('#/')
  await userEvent.click(screen.getByRole('button', { name: 'Network failure' }))
  expect(logBox().value).toContain('returned error: 503')
  expect(analyzeButton().disabled).toBe(false)
  expect(analyses).toHaveLength(0)
})

test('the button is off for an empty, blank or too long log', async () => {
  open('#/')
  expect(analyzeButton().disabled).toBe(true)
  await userEvent.type(logBox(), '   ')
  expect(analyzeButton().disabled).toBe(true)

  await userEvent.upload(
    screen.getByLabelText('Log file'),
    new File(['x'.repeat(MAX_LOG_LENGTH + 1)], 'big.log'),
  )
  await screen.findByText(/This log is too long/)
  expect(analyzeButton().disabled).toBe(true)
})

test('an error from the backend is shown', async () => {
  open('#/')
  await userEvent.type(logBox(), 'some log')
  failWith = 502
  await userEvent.click(analyzeButton())
  const alerts = await screen.findAllByRole('alert')
  expect(alerts[0].textContent).toBe('The backend answered with status 502. Is it running?')
})

test('a rate-limit refusal says to wait', async () => {
  open('#/')
  await userEvent.type(logBox(), 'some log')
  failWith = 429
  await userEvent.click(analyzeButton())
  const alerts = await screen.findAllByRole('alert')
  expect(alerts[0].textContent).toBe('Too many analyses from here. Wait a minute and try again.')
})

test('the recent list stops at 10', async () => {
  analyses = Array.from({ length: 12 }, (_, i) => analysis(12 - i))
  open('#/')
  await screen.findByRole('link', { name: '#12 INFRA_NETWORK' })
  expect(screen.getAllByRole('listitem')).toHaveLength(10)
})

test('only failures seen at least twice are recurring', async () => {
  groups = [group(2, 'seen twice'), group(1, 'seen once')]
  open('#/groups')
  await screen.findByRole('heading', { name: 'INFRA_NETWORK, seen 2 times' })
  expect(screen.queryByText('seen once')).toBeNull()
  expect(screen.getByRole('link', { name: 'Open the latest analysis' }).getAttribute('href')).toBe('#/analyses/7')
})

test('the detail page explains UNKNOWN and shows missing values', async () => {
  analyses = [analysis(3, { failureClass: 'UNKNOWN', fingerprint: null, failingStep: null })]
  open('#/analyses/3')
  await screen.findByText(/No rule matched this log/)
  expect(screen.getByText('Not found')).toBeTruthy()
  expect(screen.getByText('None')).toBeTruthy()
})

test('an analysis that does not exist says so', async () => {
  open('#/analyses/99')
  expect((await screen.findByRole('alert')).textContent).toBe('Not found.')
})

test('the menu switches pages', async () => {
  open('#/')
  await userEvent.click(within(screen.getByRole('navigation')).getByRole('link', { name: 'Recurring failures' }))
  await screen.findByRole('heading', { name: 'Recurring failures' })
})

test('the flaky page shows flaky tests and, separately, consistent failures', async () => {
  flaky = agreed.flaky
  open('#/flaky')
  const flakyTable = (await screen.findByRole('heading', { name: 'Failed, then passed on re-run' }))
    .nextElementSibling as HTMLElement
  expect(within(flakyTable).getByText('org.example.CalcTest.adds')).toBeTruthy()
  expect(within(flakyTable).getByText('failed 2 times, passed on re-run (1 run)')).toBeTruthy()
  expect(within(flakyTable).queryByText('org.example.CalcTest.subtracts')).toBeNull()
  const consistent = screen.getByRole('heading', { name: 'Consistent failures' })
  const consistentTable = consistent.nextElementSibling?.nextElementSibling as HTMLElement
  expect(within(consistentTable).getByText('org.example.CalcTest.subtracts')).toBeTruthy()
  expect(within(consistentTable).getByText('failed every attempt (3 attempts, 1 run)')).toBeTruthy()
  expect(within(consistentTable).getByRole('link').getAttribute('href')).toBe(
    'https://github.com/some-org/some-repo/actions/runs/124',
  )
})

test('the flaky page says when nothing was found', async () => {
  open('#/')
  await userEvent.click(within(screen.getByRole('navigation')).getByRole('link', { name: 'Flaky tests' }))
  expect(await screen.findByText('No flaky test found yet.')).toBeTruthy()
  expect(screen.getByText('No consistent failure found yet.')).toBeTruthy()
})
