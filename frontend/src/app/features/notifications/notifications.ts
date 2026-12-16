import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';

import { Notification, NotificationType } from '../../core/api/models';
import { NotificationApiService } from '../../core/api/notification-api.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';

/**
 * Écran principal de notification-service (Adam) : liste paginée des notifications
 * du client connecté, badge de non-lues synchronisé et marquage "lu" idempotent.
 */
@Component({
  selector: 'app-notifications',
  imports: [DatePipe],
  templateUrl: './notifications.html',
  styleUrl: './notifications.scss',
})
export class Notifications {
  private readonly api = inject(NotificationApiService);
  protected readonly unread = inject(UnreadCountService);

  protected items: Notification[] = [];
  protected pageNumber = 0;
  protected totalPages = 0;
  protected totalElements = 0;
  protected loading = true;
  protected error: string | null = null;

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading = true;
    this.error = null;
    this.api.me(this.pageNumber, 10).subscribe({
      next: (page) => {
        this.items = page.content;
        this.totalPages = page.page.totalPages;
        this.totalElements = page.page.totalElements;
        this.loading = false;
        this.unread.refresh();
      },
      error: () => {
        this.error =
          'Impossible de charger les notifications. Vérifiez que notification-service et la gateway sont démarrés.';
        this.loading = false;
      },
    });
  }

  protected markAsRead(notification: Notification): void {
    if (notification.read) {
      return;
    }
    this.api.markAsRead(notification.id).subscribe({
      next: () => {
        notification.read = true;
        this.unread.refresh();
      },
      error: () => this.load(),
    });
  }

  protected previous(): void {
    if (this.pageNumber > 0) {
      this.pageNumber--;
      this.load();
    }
  }

  protected next(): void {
    if (this.pageNumber < this.totalPages - 1) {
      this.pageNumber++;
      this.load();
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
