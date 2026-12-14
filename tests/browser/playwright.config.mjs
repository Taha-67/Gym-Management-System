import { defineConfig } from '@playwright/test';

const baseURL = 'http://127.0.0.1:' + (process.env.GYMSTACK_DEMO_PORT || 8766) + '/Gym-Management-System/';

export default defineConfig({
  testDir: '.',
  workers: 2,
  use: {
    baseURL,
    launchOptions: { executablePath: process.env.GYMSTACK_CHROMIUM },
  },
  webServer: {
    command: 'node server.mjs',
    url: baseURL,
  },
});
