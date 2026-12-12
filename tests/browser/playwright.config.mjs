import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: '.',
  workers: 2,
  use: {
    baseURL: 'http://127.0.0.1:8766/Gym-Management-System/',
    launchOptions: { executablePath: process.env.GYMSTACK_CHROMIUM },
  },
  webServer: {
    command: 'node server.mjs',
    url: 'http://127.0.0.1:8766/Gym-Management-System/',
  },
});
