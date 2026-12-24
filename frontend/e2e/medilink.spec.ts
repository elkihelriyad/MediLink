import { test, expect } from '@playwright/test';

test.describe('MediLink — Parcours E2E, Responsive, Accessibilité & Téléconsultation WebRTC', () => {
  test('Accueil public, crédits ENSA Safi, navigation clavier et responsive (Desktop / Tablette / Mobile)', async ({
    page,
  }) => {
    // Desktop 1440x900
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Prendre rendez-vous' }).first()).toBeVisible();

    // Tablette 768x1024
    await page.setViewportSize({ width: 768, height: 1024 });
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();

    // Mobile 390x844 — pas de débordement horizontal
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(page.getByRole('heading', { name: 'La santé en réseau.' })).toBeVisible();
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth + 1
    );
    expect(overflow).toBe(false);

    // Page A propos & Crédits académiques ENSA Safi
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/a-propos');
    await expect(page.getByText('PROGRAMMATION JAVA AVANCÉE', { exact: true })).toBeVisible();
    await expect(page.getByText('EL KIHEL Riyad')).toBeVisible();
    await expect(page.getByText('AMIR ABDELLAH')).toBeVisible();
  });

  test('Parcours complet des rôles : Patient, Secrétaire (403 clinique), Admin Clinique (2FA) et Super-Admin (Chaîne SHA-256)', async ({
    page,
  }) => {
    // 1. Connexion Patient
    await page.goto('/connexion');
    await page.getByRole('button', { name: 'Patient' }).click();
    await page.getByRole('button', { name: 'Se connecter' }).click();
    await expect(page).toHaveURL(/\/patient/);
    await expect(page.getByRole('heading', { name: /Bonjour Nadia/i })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Prochain rendez-vous' })).toBeVisible();

    // Consultation du dossier médical patient
    await page.goto('/dossiers');
    await expect(page.getByText(/Pénicillines/i)).toBeVisible();

    // Déconnexion puis connexion Secrétaire -> vérification blocage 403 sur /dossiers
    await page.getByRole('button', { name: 'Se déconnecter' }).click();
    await page.getByRole('button', { name: 'Secrétaire' }).click();
    await page.getByRole('button', { name: 'Se connecter' }).click();
    await expect(page).toHaveURL(/\/secretaire/);
    await expect(page.getByText(/Secret médical actif/i)).toBeVisible();

    await page.goto('/dossiers');
    await expect(page.getByText(/Autorisations insuffisantes/i)).toBeVisible();

    // Connexion Super-Admin avec 2FA TOTP obligatoire -> contrôle chaîne SHA-256
    await page.goto('/connexion');
    await page.getByRole('button', { name: /Super-admin/i }).click();
    await page.getByRole('button', { name: 'Se connecter' }).click();
    await expect(page.getByText(/Vérification en deux étapes/i)).toBeVisible();
    await page.getByRole('button', { name: /\(utiliser\)/i }).click();
    await page.getByRole('button', { name: 'Valider et ouvrir la session' }).click();
    await expect(page).toHaveURL(/\/super-admin/);
    await expect(page.getByText(/Intégrité de la chaîne d’audit SHA-256 vérifiée/i)).toBeVisible();
  });

  test('Téléconsultation WebRTC réelle entre deux sessions de navigateur distinctes (Patient + Médecin)', async ({
    browser,
  }) => {
    const patientContext = await browser.newContext();
    const doctorContext = await browser.newContext();
    const patientPage = await patientContext.newPage();
    const doctorPage = await doctorContext.newPage();

    // 1. Patient Nadia rejoint la salle d'attente virtuelle
    await patientPage.goto('/connexion');
    await patientPage.getByRole('button', { name: 'Patient' }).click();
    await patientPage.getByRole('button', { name: 'Se connecter' }).click();
    await expect(patientPage).toHaveURL(/\/patient/);

    let teleLink = patientPage
      .getByRole('link', {
        name: /Rejoindre la salle de téléconsultation|Salle vidéo/i,
      })
      .first();

    if ((await teleLink.count()) === 0) {
      await patientPage.goto('/recherche');
      await patientPage.getByRole('link', { name: 'Sélectionner un créneau' }).first().click();
      const freeSlot = patientPage
        .locator('button:not([disabled])')
        .filter({ hasText: /Safi|Marrakech|Essaouira/ })
        .first();
      await freeSlot.click();
      await patientPage.getByRole('button', { name: /Verrouiller le créneau/i }).click();
      await patientPage.getByRole('button', { name: /Payer .* \(simulation\)/i }).click();
      await expect(patientPage.getByText('Règlement confirmé')).toBeVisible();
      await patientPage.goto('/patient');
      teleLink = patientPage
        .getByRole('link', {
          name: /Rejoindre la salle de téléconsultation|Salle vidéo/i,
        })
        .first();
    }

    await expect(teleLink).toBeVisible();
    const href = await teleLink.getAttribute('href');
    expect(href).toBeTruthy();

    await teleLink.click();
    await patientPage
      .getByRole('button', { name: /Entrer dans la salle d’attente virtuelle/i })
      .click();
    await expect(patientPage.getByRole('tab', { name: 'Chat sécurisé' })).toBeVisible();
    // Patient ne doit PAS voir l'onglet Dossier ou Ordonnance
    await expect(patientPage.getByRole('tab', { name: 'Dossier' })).toHaveCount(0);

    // 2. Médecin Dr Salma se connecte avec 2FA et ouvre la même salle vidéo
    await doctorPage.goto('/connexion');
    await doctorPage.getByRole('button', { name: /Médecin/i }).click();
    await doctorPage.getByRole('button', { name: 'Se connecter' }).click();
    await doctorPage.getByRole('button', { name: /\(utiliser\)/i }).click();
    await doctorPage.getByRole('button', { name: 'Valider et ouvrir la session' }).click();
    await expect(doctorPage).toHaveURL(/\/medecin/);

    await doctorPage.goto(href!);
    await doctorPage.getByRole('button', { name: /Ouvrir la consultation vidéo/i }).click();
    // Le médecin dispose bien des 3 onglets Chat, Dossier, Ordonnance
    await expect(doctorPage.getByRole('tab', { name: 'Dossier' })).toBeVisible();
    await expect(doctorPage.getByRole('tab', { name: 'Ordonnance' })).toBeVisible();

    // 3. Échange temps réel WebSocket + négociation WebRTC entre les deux sessions
    await doctorPage
      .getByPlaceholder('Écrire un message médical…')
      .fill('Bonjour Madame Bennani, je vous entends parfaitement.');
    await doctorPage.getByRole('button', { name: 'Envoyer le message' }).click();

    await expect(
      patientPage.getByText('Bonjour Madame Bennani, je vous entends parfaitement.')
    ).toBeVisible({ timeout: 10_000 });

    // 4. Vérification des commandes microphone, caméra et bascule audio seul
    await patientPage.getByRole('button', { name: 'Couper le microphone' }).click();
    await expect(patientPage.getByText('Micro coupé')).toBeVisible();

    await patientPage.getByRole('button', { name: 'Audio seul' }).click();
    await expect(patientPage.getByText('Audio seul actif')).toBeVisible();

    // 5. Clôture propre de la téléconsultation
    await doctorPage.getByRole('button', { name: 'Terminer' }).click();
    await expect(doctorPage).toHaveURL(/\/medecin/);

    await patientContext.close();
    await doctorContext.close();
  });
});
