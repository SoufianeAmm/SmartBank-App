import { Component, inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { Account } from '../../core/api/models';
import { AccountApiService } from '../../core/api/account-api.service';
import {
  ACCOUNT_STATUS_LABELS,
  ACCOUNT_TYPE_LABELS,
  accountStatusClass,
  formatIban,
  formatMoney,
} from '../../core/format';
import { OperationList } from './operation-list';

/**
 * Écran d'account-service (Ahmed) pour le CLIENT :
 * ses comptes, le solde total disponible et l'historique du compte sélectionné.
 */
@Component({
  selector: 'app-accounts',
  imports: [RouterLink, OperationList],
  templateUrl: './accounts.html',
  styleUrl: './accounts.scss',
})
export class Accounts {
  private readonly api = inject(AccountApiService);

  protected accounts: Account[] = [];
  protected selectedIban: string | null = null;
  protected loading = true;
  protected error: string | null = null;

  constructor() {
    this.load();
  }

  protected get selected(): Account | undefined {
    return this.accounts.find((a) => a.iban === this.selectedIban);
  }

  /** Total des comptes ouverts (un compte clôturé a forcément un solde nul). */
  protected get totalBalance(): number {
    return this.accounts
      .filter((a) => a.status !== 'CLOSED')
      .reduce((sum, a) => sum + a.balance, 0);
  }

  protected get hasActiveAccount(): boolean {
    return this.accounts.some((a) => a.status === 'ACTIVE');
  }

  protected select(account: Account): void {
    this.selectedIban = account.iban;
  }

  protected typeLabel(account: Account): string {
    return ACCOUNT_TYPE_LABELS[account.type];
  }

  protected statusLabel(account: Account): string {
    return ACCOUNT_STATUS_LABELS[account.status];
  }

  protected statusClass(account: Account): string {
    return accountStatusClass(account.status);
  }

  protected iban(value: string): string {
    return formatIban(value);
  }

  protected money(value: number): string {
    return formatMoney(value);
  }

  private load(): void {
    this.loading = true;
    this.error = null;
    this.api.mine().subscribe({
      next: (accounts) => {
        this.accounts = accounts;
        // Par défaut : le premier compte actif, sinon le premier compte.
        const preferred = accounts.find((a) => a.status === 'ACTIVE') ?? accounts[0];
        this.selectedIban = preferred?.iban ?? null;
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.accounts = [];
        this.error =
          err.status === 404
            ? 'Votre accès en ligne n’est pas encore relié à un dossier client. Contactez votre conseiller.'
            : 'Impossible de charger vos comptes. Vérifiez que account-service et la gateway sont démarrés.';
        this.loading = false;
      },
    });
  }
}
