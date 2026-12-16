import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import { Notification, NotificationType } from '../../core/api/models';
import { NotificationApiService } from '../../core/api/notification-api.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';

interface DashboardCard {
  label: string;
  description: string;
  link: string;
}

/**
 * Tableau de bord par rôle (lead frontend Adam) :
 * - CLIENT : accès rapides + dernières notifications du service notification-service ;
 * - AGENT / ADMIN : accès rapides back-office, complétés par les écrans de chaque équipe.
 * Les écrans métier (comptes, virements, crédits...) restent la responsabilité des
 * équipes de chaque microservice ; les cartes renvoient vers leurs routes.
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

  protected recentNotifications: Notification[] = [];

  protected readonly clientCards: DashboardCard[] = [
    {
      label: 'Mes comptes',
      description: 'Consultez vos comptes, leurs soldes et leurs opérations.',
      link: '/accounts',
    },
    {
      label: 'Virements',
      description: 'Effectuez un virement entre vos comptes SmartBank.',
      link: '/transfers',
    },
    {
      label: 'Relevés',
      description: 'Historique des transactions et relevés mensuels.',
      link: '/transactions',
    },
    {
      label: 'Crédits',
      description: 'Simulez un crédit et suivez vos demandes.',
      link: '/loans',
    },
  ];

  protected readonly staffCards: DashboardCard[] = [
    {
      label: 'Clients',
      description: 'Recherchez les clients et gérez leurs profils.',
      link: '/customers',
    },
    {
      label: 'Notifications',
      description: 'Relire les notifications de démonstration.',
      link: '/notifications',
    },
  ];

  constructor() {
    if (this.auth.hasRole('CLIENT')) {
      this.notificationApi.me(0, 5).subscribe({
        next: (page) => (this.recentNotifications = page.content),
        error: () => (this.recentNotifications = []),
      });
    }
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
