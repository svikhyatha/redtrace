import { AnalysisView } from './AnalysisView'
import { getAnalysis } from './api'
import { useLoad } from './useLoad'

export function DetailPage({ id }: { id: string }) {
  const { data, error } = useLoad(() => getAnalysis(id))
  return (
    <>
      <h1>Analysis #{id}</h1>
      {error && <p role="alert">{error}</p>}
      {!data && !error && <p>Loading...</p>}
      {data && <AnalysisView analysis={data} />}
    </>
  )
}
