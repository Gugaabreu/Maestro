import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  outputDir: '../artifacts/playwright',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['json', { outputFile: '../artifacts/playwright/results.json' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://127.0.0.1:8081',
    // Traces, vídeos e screenshots podem capturar tokens ou dados pessoais da interface.
    trace: 'off',
    screenshot: 'off',
    video: 'off',
  },
});
