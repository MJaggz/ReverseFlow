import { expect, test } from '@playwright/test';

test('discovers an event and sees the live seat map', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Upcoming events' })).toBeVisible();
  await page.getByRole('button', { name: /View event/ }).first().click();
  await expect(page.getByRole('heading', { name: /seats available/ })).toBeVisible();
  await expect(page.getByRole('region', { name: 'Interactive seat map' })).toBeVisible();
});

test('registers, places a hold, and reaches confirmation', async ({ page }) => {
  const email = `playwright-${Date.now()}@example.com`;
  await page.goto('/');
  await page.getByRole('button', { name: /View event/ }).first().click();
  await page.getByRole('button', { name: /Orchestra Row 1 seat 1/ }).click();
  await page.getByRole('button', { name: /Sign in to hold seats/ }).click();
  await page.getByRole('button', { name: /New to ReserveFlow/ }).click();
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill('correct-horse-battery');
  await page.getByRole('button', { name: 'Create account' }).click();
  await page.getByRole('button', { name: /View event/ }).first().click();
  await page.getByRole('button', { name: /Orchestra Row 1 seat 1/ }).click();
  await page.getByRole('button', { name: 'Hold these seats' }).click();
  await expect(page.getByRole('heading', { name: 'Your seats are waiting.' })).toBeVisible();
  await expect(page.getByText('Time remaining')).toBeVisible();
});
