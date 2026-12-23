import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import { Account, Notification, NotificationType } from '../../core/api/models';
import { AccountApiService } from '../../core/api/account-api.service';
import { NotificationApiService } from '../../core/api/notification-api.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';

/** Icônes (SVG en ligne) des accès rapides. */
type FeatureIcon = 'accounts' | 'transfer' | 'statements' | 'loan' | 'customers' | 'bell';

interface Feature {
  label: string;
  description: string;
  link: string;
  icon: FeatureIcon;
}

interface Highlight {
  title: string;
  text: string;
  tone: 'green' | 'blue' | 'purple';
}

/**
 * Tableau de bord par rôle (lead frontend Adam, mise en page "bandeau d'accueil") :
 * - bandeau sarcelle avec accroche et deux actions principales ;
 * - bande sombre : comptes et soldes du client (ou rappel de l'espace conseiller) ;
 * - accès rapides illustrés, encarts colorés, dernières notifications.
 * Les écrans métier restent la responsabilité des équipes de chaque microservice.
 */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, DatePipe],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard {
  protected readonly auth = inject(AuthService);
  protected readonly unread = inject(UnreadCountService);
  private readonly notificationApi = inject(NotificationApiService);
  private readonly accountApi = inject(AccountApiService);

  protected readonly isClient = this.auth.hasRole('CLIENT');
  protected readonly isStaff = this.auth.hasRole('AGENT', 'ADMIN');

  protected recentNotifications: Notification[] = [];
  protected accounts: Account[] = [];
  protected accountsLoaded = false;

  protected readonly clientFeatures: Feature[] = [
    { label: 'Mes comptes', description: 'Soldes et opérations de chacun de vos comptes.', link: '/accounts', icon: 'accounts' },
    { label: 'Virements', description: 'Envoyez de l’argent en quelques secondes, sans double débit.', link: '/transfers', icon: 'transfer' },
    { label: 'Relevés', description: 'Historique des transactions et relevés mensuels.', link: '/transactions', icon: 'statements' },
    { label: 'Crédits', description: 'Simulez un crédit et suivez vos demandes.', link: '/loans', icon: 'loan' },
  ];

  protected readonly staffFeatures: Feature[] = [
    { label: 'Clients', description: 'Recherchez, créez et gérez les profils clients.', link: '/customers', icon: 'customers' },
    { label: 'Notifications', description: 'Relire les notifications de démonstration.', link: '/notifications', icon: 'bell' },
  ];

  protected readonly highlights: Highlight[] = [
    { title: 'Virements sécurisés', text: 'Chaque demande est identifiée : un double clic ne débite jamais deux fois.', tone: 'green' },
    { title: 'Plafonds maîtrisés', text: '50 000 MAD par virement et 100 000 MAD par jour, contrôlés avant tout débit.', tone: 'blue' },
    { title: 'Toujours informé', text: 'Ouverture de compte, virement, crédit : une notification à chaque événement.', tone: 'purple' },
  ];

  constructor() {
    if (this.isClient) {
      this.notificationApi.me(0, 5).subscribe({
        next: (page) => (this.recentNotifications = page.content),
        error: () => (this.recentNotifications = []),
      });
      this.accountApi.mine().subscribe({
        next: (accounts) => {
          this.accounts = accounts;
          this.accountsLoaded = true;
        },
        error: () => (this.accountsLoaded = true),
      });
    }
  }

  protected get firstName(): string {
    return this.auth.fullName.split(' ')[0] || this.auth.username;
  }

  /** Somme des soldes des comptes actifs (affichée en tête de la bande sombre). */
  protected get totalBalance(): number {
    return this.accounts.filter((a) => a.status === 'ACTIVE').reduce((sum, a) => sum + a.balance, 0);
  }

  /** Bande sombre : au plus 4 comptes affichés, les autres restent dans "Mes comptes". */
  protected get bandAccounts(): Account[] {
    return this.accounts.slice(0, 4);
  }

  protected money(value: number): string {
    return new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value);
  }

  /** IBAN raccourci pour la bande : "•••• 0760". */
  protected shortIban(iban: string): string {
    return '•••• ' + iban.slice(-4);
  }

  protected accountType(account: Account): string {
    return account.type === 'SAVINGS' ? 'Épargne' : 'Courant';
  }

  protected typeLabel(type: NotificationType): string {
    const labels: Record<NotificationType, string> = {
      WELCOME: 'Bienvenue',
      ACCOUNT_CREATED: 'Compte',
      TRANSFER_COMPLETED: 'Virement',
      TRANSFER_FAILED: 'Alerte',
      LOAN_DECIDED: 'Crédit',
      STATEMENT_GENERATED: 'Relevé',
    };
    return labels[type];
  }
}
