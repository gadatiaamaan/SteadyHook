import '@fontsource-variable/figtree'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App } from './App'
import { serverApi } from './api/serverApi'
import { createDemoApi } from './demo/demoApi'
import './styles.css'

const isDemo = import.meta.env.VITE_DEMO === 'true'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App api={isDemo ? createDemoApi() : serverApi} isDemo={isDemo} />
  </StrictMode>,
)
