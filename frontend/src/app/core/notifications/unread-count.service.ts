import { inject, Injectable, signal } from '@angular/core';

import { NotificationApiService } from '../api/notification-api.service';

/**
 * Compteur de notifications non lues partagé par toute l'application :
 * - le shell l'affiche dans la barre de navigation (rafraîchi au démarrage puis chaque minute) ;
 * - les écrans (notifications, tableau de bord) appellent refresh() après une action
 *   pour mettre le badge à jour sans recharger la page.
 */
@Injectable({ providedIn: 'root' })
export class UnreadCountService {
  private readonly api = inject(NotificationApiService);

  private readonly _count = signal(0);
  readonly count = this._count.asReadonly();

  refresh(): void {
    this.api.unreadCount().subscribe({
      next: (response) => this._count.set(response.count),
      error: () => this._count.set(0),
    });
  }
}
