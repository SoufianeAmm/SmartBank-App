import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { Account, AccountStatus, AccountType, Customer } from '../../core/api/models';
import { AccountApiService } from '../../core/api/account-api.service';
import { CustomerApiService } from '../../core/api/customer-api.service';
import { problemMessage } from '../../core/api/errors';
import {
  ACCOUNT_STATUS_LABELS,
  ACCOUNT_TYPE_LABELS,
  accountStatusClass,
  formatIban,
  formatMoney,
} from '../../core/format';
import { OperationList } from '../accounts/operation-list';

/** Message affiché après une action de l'agent. */
interface Feedback {
  kind: 'success' | 'error';
  message: string;
}

/**
 * Fiche client pour AGENT / ADMIN (customer-service + account-service, Ahmed) :
 * profil, comptes (ouverture, blocage, réactivation, clôture, opérations)
 * et liaison de l'accès en ligne (utilisateur Keycloak).
 */
@Component({
  selector: 'app-customer-detail',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, OperationList],
  templateUrl: './customer-detail.html',
  styleUrl: './customer-detail.scss',
})
export class CustomerDetail {
  private readonly customerApi = inject(CustomerApiService);
  private readonly accountApi = inject(AccountApiService);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly customerId = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected customer: Customer | null = null;
  protected loading = true;
  protected error: string | null = null;

  protected accounts: Account[] = [];
  protected accountsError: string | null = null;
  /** Compte dont les opérations sont dépliées. */
  protected expandedIban: string | null = null;
  /** Compte en attente de confirmation de clôture. */
  protected confirmCloseIban: string | null = null;
  /** Compte dont le statut est en cours de modification. */
  protected busyIban: string | null = null;
  protected feedback: Feedback | null = null;

  protected readonly openForm = this.fb.group({
    type: ['CURRENT' as AccountType, Validators.required],
    initialDeposit: [
      null as number | null,
      [Validators.min(0), Validators.pattern(/^\d+(\.\d{1,2})?$/)],
    ],
  });
  protected opening = false;

  protected readonly linkForm = this.fb.group({
    keycloakUserId: ['', [Validators.required, Validators.maxLength(64)]],
  });
  protected linking = false;

  protected readonly accountTypes: AccountType[] = ['CURRENT', 'SAVINGS'];

  constructor() {
    this.loadCustomer();
    this.loadAccounts();
  }

  // ------------------------------------------------------------------ comptes

  protected openAccount(): void {
    if (this.openForm.invalid || this.opening) {
      this.openForm.markAllAsTouched();
      return;
    }
    const { type, initialDeposit } = this.openForm.getRawValue();
    this.opening = true;
    this.feedback = null;
    this.accountApi
      .create({
        customerId: this.customerId,
        type,
        initialDeposit: initialDeposit ? Number(initialDeposit) : undefined,
      })
      .subscribe({
        next: (account) => {
          this.opening = false;
          this.openForm.reset({ type: 'CURRENT', initialDeposit: null });
          this.feedback = {
            kind: 'success',
            message: `${ACCOUNT_TYPE_LABELS[account.type]} ouvert : ${formatIban(account.iban)}.`,
          };
          this.loadAccounts();
        },
        error: (err: HttpErrorResponse) => {
          this.opening = false;
          this.feedback = {
            kind: 'error',
            message: problemMessage(err, 'Le service des comptes ne répond pas, réessayez plus tard.'),
          };
        },
      });
  }

  protected toggleOperations(account: Account): void {
    this.expandedIban = this.expandedIban === account.iban ? null : account.iban;
  }

  protected block(account: Account): void {
    this.changeStatus(account, 'BLOCKED', 'Compte bloqué.');
  }

  protected reactivate(account: Account): void {
    this.changeStatus(account, 'ACTIVE', 'Compte réactivé.');
  }

  /** La clôture est irréversible : premier clic = demande de confirmation. */
  protected close(account: Account): void {
    if (this.confirmCloseIban !== account.iban) {
      this.confirmCloseIban = account.iban;
      return;
    }
    this.changeStatus(account, 'CLOSED', 'Compte clôturé.');
  }

  protected cancelClose(): void {
    this.confirmCloseIban = null;
  }

  // ------------------------------------------------------------------ accès en ligne

  protected linkUser(): void {
    if (this.linkForm.invalid || this.linking) {
      this.linkForm.markAllAsTouched();
      return;
    }
    this.linking = true;
    this.feedback = null;
    this.customerApi
      .linkKeycloakUser(this.customerId, this.linkForm.getRawValue().keycloakUserId.trim())
      .subscribe({
        next: () => {
          this.linking = false;
          this.linkForm.reset();
          this.feedback = {
            kind: 'success',
            message: 'Accès en ligne relié : le client voit désormais ses comptes en se connectant.',
          };
        },
        error: (err: HttpErrorResponse) => {
          this.linking = false;
          this.feedback = {
            kind: 'error',
            message: problemMessage(err, 'Le service clients ne répond pas, réessayez plus tard.'),
          };
        },
      });
  }

  // ------------------------------------------------------------------ affichage

  protected typeLabel(type: AccountType): string {
    return ACCOUNT_TYPE_LABELS[type];
  }

  protected statusLabel(status: AccountStatus): string {
    return ACCOUNT_STATUS_LABELS[status];
  }

  protected statusClass(status: AccountStatus): string {
    return accountStatusClass(status);
  }

  protected iban(value: string): string {
    return formatIban(value);
  }

  protected money(value: number): string {
    return formatMoney(value);
  }

  protected showOpenError(): boolean {
    const control = this.openForm.controls.initialDeposit;
    return control.invalid && (control.touched || control.dirty);
  }

  // ------------------------------------------------------------------ chargements

  private changeStatus(account: Account, status: AccountStatus, success: string): void {
    this.busyIban = account.iban;
    this.confirmCloseIban = null;
    this.feedback = null;
    this.accountApi.changeStatus(account.iban, status).subscribe({
      next: (updated) => {
        this.busyIban = null;
        this.accounts = this.accounts.map((a) => (a.iban === updated.iban ? updated : a));
        this.feedback = { kind: 'success', message: `${success} ${formatIban(updated.iban)}` };
      },
      error: (err: HttpErrorResponse) => {
        this.busyIban = null;
        this.feedback = {
          kind: 'error',
          message: problemMessage(err, 'Le service des comptes ne répond pas, réessayez plus tard.'),
        };
      },
    });
  }

  private loadCustomer(): void {
    this.customerApi.get(this.customerId).subscribe({
      next: (customer) => {
        this.customer = customer;
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.error =
          err.status === 404
            ? 'Ce client n’existe pas.'
            : 'Impossible de charger le client. Vérifiez que customer-service et la gateway sont démarrés.';
        this.loading = false;
      },
    });
  }

  private loadAccounts(): void {
    this.accountApi.byCustomer(this.customerId).subscribe({
      next: (page) => {
        this.accounts = page.content;
        this.accountsError = null;
      },
      error: () => {
        this.accounts = [];
        this.accountsError =
          'Impossible de charger les comptes. Vérifiez que account-service est démarré.';
      },
    });
  }
}
