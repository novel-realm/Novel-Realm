import path from 'node:path'
import { lingui } from '@lingui/vite-plugin'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const polling = (process.env.VITE_USE_POLLING ?? '') !== ''

export default defineConfig({
  plugins: [
    react(),
    // A text without its French translation fails the build instead of showing in English.
    lingui({ macroTransform: true, failOnMissing: true, failOnCompileError: true }),
    tailwindcss(),
  ],
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  build: {
    rolldownOptions: {
      output: {
        codeSplitting: {
          // React and its renderer in a chunk of their own. Since Rolldown 1.3, the modules the entry shares with the
          // pages are folded into the entry instead of a common chunk beside it, which made the entry the one chunk
          // that dwarfs the rest. This chunk changes only with a React upgrade, so it also stays cached across deploys.
          groups: [{ name: 'react', test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/ }],
        },
      },
    },
  },
  server: {
    // Listens on every interface, not only 127.0.0.1: under WSL2 the Windows browser reaches the server through
    // localhost:5173 only this way.
    host: true,
    // File events do not always cross a volume mounted into a container, so hot reload never fires there: polling is
    // turned on by VITE_USE_POLLING only, and costs nothing outside Docker.
    ...(polling ? { watch: { usePolling: true } } : {}),
  },
})
