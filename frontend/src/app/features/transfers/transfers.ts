import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { Account, Transfer, TransferProblem, TransferStatus } from '../../core/api/models';
import { TransferApiService } from '../../core/api/transfer-api.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';

/** Résultat affiché sous le formulaire après une demande de virement. */
interface Outcome {
  kind: 'success' | 'pending' | 'refused' | 'error';
  title: string;
  message: string;
}

/** IBAN SmartBank : MA + 26 chiffres (même règle que transfer-service). */
const IBAN_PATTERN = /^MA\d{26}$/;

/** Plafond par virement (transfer-service.yml : smartbank.transfers.max-amount-per-transfer). */
export const MAX_AMOUNT = 50000;

/**
 * Écran de transfer-service (Soufiane) : nouveau virement + historique des virements du client.
 *
 * Idempotence : l'Idempotency-Key (UUID) est liée au CONTENU de la demande. Tant qu'aucune
 * réponse définitive n'est connue (coupure réseau, service indisponible), renvoyer la même
 * demande réutilise la même clé : transfer-service la reconnaît et ne crée jamais deux virements.
 * Une demande au contenu différent, ou envoyée après une réponse définitive, reçoit une nouvelle clé.
 */
@Component({
  selector: 'app-transfers',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './transfers.html',
  styleUrl: './transfers.scss',
})
export class Transfers {
  private readonly api = inject(TransferApiService);
  private readonly unread = inject(UnreadCountService);

  protected readonly maxAmount = MAX_AMOUNT;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    sourceIban: ['', Validators.required],
    targetIban: ['', [Validators.required, Validators.pattern(IBAN_PATTERN)]],
    amount: [
      null as number | null,
      [
        Validators.required,
        Validators.min(0.01),
        Validators.max(MAX_AMOUNT),
        Validators.pattern(/^\d+(\.\d{1,2})?$/),
      ],
    ],
    label: ['', Validators.maxLength(140)],
  });

  protected accounts: Account[] = [];
  protected accountsError: string | null = null;

  protected submitting = false;
  protected outcome: Outcome | null = null;
  /** Dernière demande sans réponse définitive, et sa clé (null = la prochaine aura une nouvelle clé). */
  private unconfirmed: { payload: string; key: string } | null = null;

  protected history: Transfer[] = [];
  protected pageNumber = 0;
  protected totalPages = 0;
  protected historyLoading = true;
  protected historyError: string | null = null;

  constructor() {
    this.loadAccounts();
    this.loadHistory();
  }

  /** Seuls les comptes actifs peuvent être débités. */
  protected get activeAccounts(): Account[] {
    return this.accounts.filter((a) => a.status === 'ACTIVE');
  }

  protected submit(): void {
    this.normalizeTargetIban();
    if (this.form.invalid || this.submitting) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const request = {
      sourceIban: value.sourceIban,
      targetIban: value.targetIban,
      amount: Number(value.amount),
      label: value.label.trim() || undefined,
    };
    const payload = JSON.stringify(request);
    if (this.unconfirmed?.payload !== payload) {
      this.unconfirmed = { payload, key: crypto.randomUUID() };
    }
    this.submitting = true;
    this.outcome = null;

    this.api
      .create(request, this.unconfirmed.key)
      .subscribe({
        next: (response) => {
          const transfer = response.body as Transfer;
          this.outcome =
            response.status === 201
              ? {
                  kind: 'success',
                  title: 'Virement effectué',
                  message: `${this.money(transfer.amount)} ${transfer.currency} ont été envoyés vers ${transfer.targetIban}.`,
                }
              : {
                  kind: 'pending',
                  title: 'Virement en cours de traitement',
                  message:
                    'Un service bancaire est momentanément indisponible. Votre virement est enregistré ' +
                    'et sera finalisé par un conseiller dès le retour du service : suivez son état dans ' +
                    'l’historique ci-dessous.',
                };
          this.finish(true);
        },
        error: (err: HttpErrorResponse) => {
          this.outcome = this.describeError(err);
          // Pas de réponse définitive (réseau, 5xx) : on garde la clé pour pouvoir rejouer sans risque.
          this.finish(err.status === 422 || err.status === 400 || err.status === 409);
        },
      });
  }

  protected previous(): void {
    if (this.pageNumber > 0) {
      this.pageNumber--;
      this.loadHistory();
    }
  }

  protected next(): void {
    if (this.pageNumber < this.totalPages - 1) {
      this.pageNumber++;
      this.loadHistory();
    }
  }

  protected statusLabel(status: TransferStatus): string {
    const labels: Record<TransferStatus, string> = {
      PENDING: 'En attente',
      DEBITED: 'En cours',
      COMPLETED: 'Effectué',
      FAILED: 'Refusé',
      COMPENSATING: 'Remboursement en cours',
      COMPENSATED: 'Remboursé',
    };
    return labels[status];
  }

  protected statusClass(status: TransferStatus): string {
    if (status === 'COMPLETED') {
      return 'tag-success';
    }
    return status === 'FAILED' || status === 'COMPENSATED' ? 'tag-alert' : 'tag-pending';
  }

  protected accountLabel(account: Account): string {
    const type = account.type === 'SAVINGS' ? 'Épargne' : 'Courant';
    return `${type} · ${account.iban} · ${this.money(account.balance)} ${account.currency}`;
  }

  protected showError(field: 'sourceIban' | 'targetIban' | 'amount' | 'label'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }

  /** Accepte un IBAN saisi avec espaces ou en minuscules (comme transfer-service). */
  private normalizeTargetIban(): void {
    const control = this.form.controls.targetIban;
    const normalized = control.value.replace(/\s+/g, '').toUpperCase();
    if (normalized !== control.value) {
      control.setValue(normalized, { emitEvent: false });
    }
  }

  private finish(definitive: boolean): void {
    this.submitting = false;
    if (definitive) {
      this.unconfirmed = null;
    }
    // Soldes, historique et badge de notifications ont pu changer.
    this.loadAccounts();
    this.pageNumber = 0;
    this.loadHistory();
    this.unread.refresh();
  }

  private describeError(err: HttpErrorResponse): Outcome {
    const problem = (err.error ?? {}) as TransferProblem;
    if (err.status === 422) {
      return problem.transferStatus === 'COMPENSATED'
        ? {
            kind: 'refused',
            title: 'Virement annulé, votre compte a été remboursé',
            message: `${problem.detail ?? 'Le compte bénéficiaire a refusé le virement'}. Le montant débité vous a été restitué.`,
          }
        : {
            kind: 'refused',
            title: 'Virement refusé',
            message: problem.detail ?? 'Le virement a été refusé.',
          };
    }
    if (err.status === 400) {
      const details = problem.errors ? Object.values(problem.errors).join(' · ') : null;
      return {
        kind: 'refused',
        title: 'Demande invalide',
        message: details ?? problem.detail ?? 'Vérifiez les champs du formulaire.',
      };
    }
    if (err.status === 409) {
      return {
        kind: 'refused',
        title: 'Demande déjà traitée',
        message: problem.detail ?? 'Cette demande a déjà été envoyée avec un autre contenu.',
      };
    }
    return {
      kind: 'error',
      title: 'Virement non confirmé',
      message:
        'Le service ne répond pas pour le moment. Vous pouvez renvoyer le formulaire tel quel : ' +
        'la même demande sera rejouée, sans risque de double virement.',
    };
  }

  private loadAccounts(): void {
    this.api.myAccounts().subscribe({
      next: (accounts) => {
        this.accounts = accounts;
        this.accountsError = null;
        const source = this.form.controls.sourceIban;
        if (!source.value && this.activeAccounts.length > 0) {
          source.setValue(this.activeAccounts[0].iban, { emitEvent: false });
        }
      },
      error: () => {
        this.accounts = [];
        this.accountsError =
          'Impossible de charger vos comptes. Vérifiez que account-service et la gateway sont démarrés.';
      },
    });
  }

  private loadHistory(): void {
    this.historyLoading = true;
    this.historyError = null;
    this.api.mine(this.pageNumber, 10).subscribe({
      next: (page) => {
        this.history = page.content;
        this.totalPages = page.page.totalPages;
        this.historyLoading = false;
      },
      error: () => {
        this.historyError =
          'Impossible de charger l’historique. Vérifiez que transfer-service et la gateway sont démarrés.';
        this.historyLoading = false;
      },
    });
  }

  /** Montant au format français (1 234,50), sans dépendre de la locale Angular. */
  protected money(value: number): string {
    return new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(
      value,
    );
  }
}
