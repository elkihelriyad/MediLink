# Interface de MediLink

La page d’accueil aide le patient à trouver un praticien. Dans les espaces de travail, les actions se concentrent sur le rendez-vous, le paiement ou le dossier sélectionné. Les deux contextes partagent les mêmes couleurs et composants.

Les références visuelles du projet sont Livera pour l’accueil et Youcare pour la grille horaire de l’agenda.

## Couleurs

Les [variables CSS](frontend/src/styles/tokens.css) définissent la palette. La [configuration Tailwind](frontend/tailwind.config.ts) associe ces variables aux classes de l’interface.

| Usage | Classe ou variable | Valeur |
|---|---|---|
| Texte principal et pied de page | `text-ink`, `bg-night` | `#101E38` |
| Action principale et focus | `bg-cobalt`, `--color-focus` | `#184EC1` |
| Survol des boutons principaux | `hover:bg-deep` | `#11398C` |
| Texte secondaire | `text-muted` | `#405574` |
| Fond des espaces de travail | `bg-mist` | `#EDF4FC` |
| Cartes et formulaires | `bg-paper` | `#FFFFFF` |
| Séparateurs | `border-rule` | `#D5E2F2` |

Le [logo](frontend/src/components/brand/MediLinkLogo.tsx) mesure 34 × 34 px. Sur le fond sombre du pied de page, la variante [sur fond blanc](frontend/public/medilink-footer.svg) conserve le contraste des deux branches du symbole.

## Typographie et espacement

- **Rethink Sans** pour les titres et le nom de l’application.
- **Onest** pour les paragraphes, champs, boutons et tableaux.
- **JetBrains Mono** pour les codes de vérification et les empreintes.

L’échelle d’espacement va de 2 à 96 px. Les éléments proches utilisent généralement 8 ou 12 px d’écart. Les groupes de champs et les cartes disposent de 16 ou 24 px. Les rayons sont de 8 px pour les contrôles et de 12 px pour les cartes.

## Composants et navigation

- [PublicLayout](frontend/src/components/layout/PublicLayout.tsx) regroupe la navigation publique et le pied de page.
- [WorkspaceLayout](frontend/src/components/layout/WorkspaceLayout.tsx) adapte les entrées de navigation au rôle connecté.
- [DataStateView](frontend/src/components/ui/DataStateView.tsx) affiche le chargement, les erreurs et les listes vides. En cas d’erreur, une action de reprise peut être proposée.
- [StatusPill](frontend/src/components/ui/StatusPill.tsx) accompagne la couleur d’un libellé. Les états de réussite, d’attente et d’erreur disposent chacun d’une couleur de texte et de fond.

## Accessibilité

La [feuille de style principale](frontend/src/styles/index.css) dessine un contour de 2 px au focus clavier et tient compte de `prefers-reduced-motion`. Pour vérifier un changement de mise en page, parcourir les commandes au clavier et contrôler les libellés sur petit écran. Les [scénarios Playwright](frontend/e2e/medilink.spec.ts) couvrent plusieurs tailles de fenêtre.
