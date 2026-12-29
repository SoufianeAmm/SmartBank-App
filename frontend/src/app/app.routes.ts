import { Routes } from '@angular/router';

import { roleGuard } from './core/auth/role.guard';
import { Shell } from './core/layout/shell';

/**
 * Routing centralisé (lead frontend Adam).
 *
 * Convention pour les équipes :
 *   { path: 'mon-ecran', canActivate: [roleGuard], loadComponent: ..., data: { roles: [...], title: '...' } }
 * - canActivate: [roleGuard] est OBLIGATOIRE sur chaque route : les guards ne sont pas hérités,
 *   le rôle demandé est vérifié via data.roles (sans data.roles = simple exigence de connexion) ;
 * - loadComponent garde le bundle initial léger (lazy loading) ;
 * - data.team alimente la page d'attente (placeholder) tant que l'écran n'est pas livré.
 */
export const routes: Routes = [
  {
    path: '',
    component: Shell,
    canActivate: [roleGuard],
    children: [
      {
        path: '',
        canActivate: [roleGuard],
        loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.Dashboard),
        title: 'Tableau de bord — SmartBank',
      },
      {
        // Écran de notification-service (Adam) — entièrement fonctionnel.
        path: 'notifications',
        canActivate: [roleGuard],
        loadComponent: () =>
          import('./features/notifications/notifications').then((m) => m.Notifications),
        title: 'Mes notifications — SmartBank',
      },
      {
        // Écran d'account-service (Ahmed) : comptes, solde total, opérations.
        path: 'accounts',
        canActivate: [roleGuard],
        data: { roles: ['CLIENT'], label: 'Mes comptes', team: 'account-service (Ahmed)' },
        loadComponent: () => import('./features/accounts/accounts').then((m) => m.Accounts),
        title: 'Mes comptes — SmartBank',
      },
      {
        // Écran de transfer-service (Soufiane) : nouveau virement + historique.
        path: 'transfers',
        canActivate: [roleGuard],
        data: { roles: ['CLIENT'], label: 'Virements', team: 'transfer-service (Soufiane)' },
        loadComponent: () => import('./features/transfers/transfers').then((m) => m.Transfers),
        title: 'Virements — SmartBank',
      },
      {
        // Écran de transaction-service (Youssef) : mouvements par mois, export CSV ;
        // conseillers : consultation d'un compte et job des relevés mensuels.
        path: 'transactions',
        canActivate: [roleGuard],
        data: { roles: ['CLIENT', 'AGENT', 'ADMIN'], label: 'Relevés', team: 'transaction-service (Youssef)' },
        loadComponent: () =>
          import('./features/transactions/transactions').then((m) => m.Transactions),
        title: 'Relevés — SmartBank',
      },
      {
        // Écran de loan-service : simulateur et demandes du client ;
        // conseillers : décision sur les demandes en attente.
        path: 'loans',
        canActivate: [roleGuard],
        data: { roles: ['CLIENT', 'AGENT', 'ADMIN'], label: 'Crédits', team: 'loan-service (Mohamed Amine)' },
        loadComponent: () => import('./features/loans/loans').then((m) => m.Loans),
        title: 'Crédits — SmartBank',
      },
      {
        // Écrans de customer-service + account-service (Ahmed) : recherche, création, fiche client.
        path: 'customers',
        canActivate: [roleGuard],
        data: { roles: ['AGENT', 'ADMIN'], label: 'Clients', team: 'customer-service (Ahmed)' },
        loadComponent: () => import('./features/customers/customers').then((m) => m.Customers),
        title: 'Clients — SmartBank',
      },
      {
        path: 'customers/:id',
        canActivate: [roleGuard],
        data: { roles: ['AGENT', 'ADMIN'] },
        loadComponent: () =>
          import('./features/customers/customer-detail').then((m) => m.CustomerDetail),
        title: 'Fiche client — SmartBank',
      },
    ],
  },
  {
    path: 'forbidden',
    loadComponent: () => import('./features/forbidden/forbidden').then((m) => m.Forbidden),
    title: 'Accès refusé — SmartBank',
  },
  { path: '**', redirectTo: '' },
];
