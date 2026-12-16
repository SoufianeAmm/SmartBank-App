# Frontend SmartBank (Angular 20)

Squelette applicatif maintenu par le **lead frontend (Adam)** : layout, auth, guards,
routing, tableaux de bord par rôle. Chaque équipe ajoute les écrans de son microservice.

## Démarrage

```bash
npm install
npm start          # http://localhost:4200 (Keycloak sur 8180, gateway sur 8080)
```

## Structure

```
src/app/
├── app.routes.ts                    # Routing centralisé (lazy loading + guard par rôle)
├── core/
│   ├── auth/auth.service.ts         # Utilisateur connecté : username, roles, hasRole(), logout
│   ├── auth/role.guard.ts           # roleGuard : data.roles=['CLIENT','AGENT','ADMIN']
│   ├── layout/shell.*               # Coquille : barre de nav par rôle, badge non lues, déconnexion
│   ├── notifications/unread-count.service.ts   # Badge de notifications partagé (signal)
│   └── api/                         # Un service HTTP par microservice + modèles partagés
│       ├── models.ts                # Page<T>, ApiError, Customer, Notification...
│       ├── customer-api.service.ts  # (référence) customer-service
│       └── notification-api.service.ts          # notification-service
└── features/
    ├── dashboard/                   # Tableau de bord par rôle (CLIENT / AGENT / ADMIN)
    ├── notifications/               # Écran complet de notification-service
    ├── placeholder/                 # Page d'attente des écrans pas encore livrés
    └── forbidden/                   # Page 403 (rôle insuffisant)
```

## Ajouter un écran (pour chaque équipe)

1. Créer le composant dans `features/<service>/` (standalone, `OnPush` inutile au départ).
2. Ajouter la route dans `app.routes.ts` :

```ts
{
  path: 'mon-ecran',
  canActivate: [roleGuard],                       // OBLIGATOIRE (non hérité du parent)
  data: { roles: ['CLIENT'], label: 'Mon écran', team: 'mon-service (prénom)' },
  loadComponent: () => import('./features/mon-service/mon-ecran').then((m) => m.MonEcran),
}
```

3. Ajouter le lien de navigation dans `core/layout/shell.ts` (tableau `navItems`, filtré par rôle).
4. Utiliser les classes globales (`card`, `btn`, `tag`, `badge`, `panel`...) de `styles.scss`
   pour rester cohérent ; demander au lead avant d'introduire de nouveaux tokens de couleur.

## Conventions

- Toujours passer par la **gateway** : `environment.apiUrl` = `http://localhost:8080/api`
  (le token Keycloak est ajouté automatiquement par l'intercepteur).
- Un service HTTP Angular par microservice dans `core/api/`, modèles TypeScript dans `models.ts`.
- Errors : intercepter le format commun `ApiError` (ProblemDetail) et afficher un message clair.
- Tests unitaires (`ng test`) à côté de chaque composant/service (`*.spec.ts`).

## Tests et build

```bash
npx ng test --watch=false --browsers=ChromeHeadless   # comme en CI
npx ng build                                          # budget initial : 500 kB max
```
