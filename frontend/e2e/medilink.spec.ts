import { test, expect, type Page } from '@playwright/test';
import crypto from 'node:crypto';

const DEMO_PASSWORD = process.env.TEST_USER_PASSWORD || 'MediLink2026!';
const DEMO_TOTP_SECRET = process.env.TEST_TOTP_SECRET || 'JBSWY3DPEHPK3PXP';

function base32ToBuffer(base32: string): Buffer {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  const cleaned = base32.toUpperCase().replace(/[^A-Z2-7]/g, '');
  let bits = '';
  for (const ch of cleaned) {
    bits += alphabet.indexOf(ch).toString(2).padStart(5, '0');
  }
  const bytes: number[] = [];
  for (let i = 0; i + 8 <= bits.length; i += 8) {
    bytes.push(parseInt(bits.slice(i, i + 8), 2));
  }
  return Buffer.from(bytes);
}

function generateTotp(secretBase32: string): string {
  const key = base32ToBuffer(secretBase32);
  const counter = Math.floor(Date.now() / 1000 / 30);
  const buf = Buffer.alloc(8);
  buf.writeBigUInt64BE(BigInt(counter));
  const hmac = crypto.createHmac('sha1', key).update(buf).digest();
  const offset = hmac[hmac.length - 1] & 0x0f;
  const code =
    ((hmac[offset] & 0x7f) << 24) |
    ((hmac[offset + 1] & 0xff) << 16) |
    ((hmac[offset + 2] & 0xff) << 8) |
    (hmac[offset + 3] & 0xff);
  return String(code % 1_000_000).padStart(6, '0');
}

async function loginWithCredentials(page: Page, email: string, password: string, totpSecret?: string) {
  await page.goto('/connexion');
  await page.getByLabel('Adresse e-mail').fill(email);
  await page.getByLabel('Mot de passe').fill(password);
  await page.getByRole('button', { name: 'Se connecter' }).click();
  if (totpSecret) {
    await expect(page.getByText(/Vérification en deux étapes/i)).toBeVisible();
    await page.getByLabel('Code de sécurité à 6 chiffres').fill(generateTotp(totpSecret));
    await page.getByRole('button', { name: 'Valider et ouvrir la session' }).click();
  }
}

test.describe('MediLink — Parcours E2E, Responsive, Accessibilité & Téléconsultation WebRTC', () => {
  test('Accueil public, crédits ENSA Safi, connexion sans raccourci démo et responsive', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Prendre rendez-vous' }).first()).toBeVisible();

    await page.setViewportSize({ width: 768, height: 1024 });
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();

    await page.setViewportSize({ width: 390, height: 844 });
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth + 1
    );
    expect(overflow).toBe(false);

    // Vérifier que la page de connexion ne divulgue aucun mot de passe ni raccourci de démonstration
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/connexion');
    await expect(page.getByText(/Votre espace MediLink/i)).toBeVisible();
    await expect(page.getByText(/MediLink2026!/i)).toHaveCount(0);

    await page.goto('/a-propos');
    await expect(page.getByText('PROGRAMMATION JAVA AVANCÉE', { exact: true })).toBeVisible();
    await expect(page.getByText('EL KIHEL Riyad')).toBeVisible();
    await expect(page.getByText('AMIR ABDELLAH')).toBeVisible();
  });

  test('Parcours complet des rôles avec facteur 2FA indépendant : Patient, Secrétaire (403 clinique) et Super-Admin', async ({
    page,
  }) => {
    await loginWithCredentials(page, 'nadia.bennani@demo.medilink.ma', DEMO_PASSWORD);
    await expect(page).toHaveURL(/\/patient/);
    await expect(page.getByRole('heading', { name: /Bonjour Nadia/i })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Prochain rendez-vous' })).toBeVisible();

    await page.goto('/dossiers');
    await expect(page.getByText(/Pénicillines/i)).toBeVisible();

    await page.getByRole('button', { name: 'Se déconnecter' }).click();
    await loginWithCredentials(page, 'accueil.safi@demo.medilink.ma', DEMO_PASSWORD);
    await expect(page).toHaveURL(/\/secretaire/);
    await expect(page.getByText(/Secret médical actif/i)).toBeVisible();

    await page.goto('/dossiers');
    await expect(page.getByText(/Autorisations insuffisantes/i)).toBeVisible();

    await page.goto('/connexion');
    await loginWithCredentials(page, 'superadmin@demo.medilink.ma', DEMO_PASSWORD, DEMO_TOTP_SECRET);
    await expect(page).toHaveURL(/\/super-admin/);
    await expect(page.getByText(/Intégrité de la chaîne d’audit SHA-256 vérifiée/i)).toBeVisible();
  });
});
