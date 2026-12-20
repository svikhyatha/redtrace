import codeRegression from './examples/CODE_REGRESSION.txt?raw'
import configWorkflow from './examples/CONFIG_WORKFLOW.txt?raw'
import dependencyResolution from './examples/DEPENDENCY_RESOLUTION.txt?raw'
import infraNetwork from './examples/INFRA_NETWORK.txt?raw'
import staticAnalysis from './examples/STATIC_ANALYSIS.txt?raw'
import unknown from './examples/UNKNOWN.txt?raw'

/** Made-up logs for trying the app. ExampleLogsTest in the backend checks the class of each one. */
export const EXAMPLES = [
  { name: 'Failing test', log: codeRegression },
  { name: 'Style check', log: staticAnalysis },
  { name: 'Missing dependency', log: dependencyResolution },
  { name: 'Network failure', log: infraNetwork },
  { name: 'Wrong configuration', log: configWorkflow },
  { name: 'Unclear failure', log: unknown },
]
