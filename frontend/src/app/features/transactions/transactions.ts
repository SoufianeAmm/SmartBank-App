import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable } from 'rxjs';

import { AccountApiService } from '../../core/api/account-api.service';
import { problemMessage } from '../../core/api/errors';
import { Account, Transaction } from '../../core/api/models';
import { DateRange, TransactionApiService } from '../../core/api/transaction-api.service';
import { AuthService } from '../../core/auth/auth.service';
import { ACCOUNT_TYPE_LABELS, formatIban, formatMoney } from '../../core/format';

/** IBAN SmartBank : MA + 26 chiffres. */
const IBAN_PATTERN = /^MA\d{26}$/;

/** Mois courant au format yyyy-MM (valeur d'un <input type="month">). */
export function currentMonth(today = new Date()): string {
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`;
}

/** Mois yyyy-MM → bornes incluses yyyy-MM-dd ; mois vide = toute la période. */
export function monthRange(month: string): DateRange {
  if (!/^\d{4}-\d{2}$/.test(month)) {
    return {};
  }
  const [year, m] = month.split('-').map(Number);
  const lastDay = new Date(year, m, 0).getDate();
  return { from: `${month}-01`, to: `${month}-${String(lastDay).padStart(2, '0')}` };
}

/** Relevé au format CSV lisible par Excel en français (séparateur « ; », virgule décimale). */
export function toCsv(rows: Transaction[]): string {
  const escape = (v: string) => (/[";\n]/.test(v) ? `"${v.replace(/"/g, '""')}"` : v);
  const lines = rows.map((t) =>
    [
      t.occurredAt,
      t.iban,
      t.direction === 'CREDIT' ? 'Crédit' : 'Débit',
      (t.direction === 'CREDIT' ? t.amount : -t.amount).toFixed(2).replace('.', ','),
      t.currency,
      escape(t.label ?? ''),
      t.transferId,
    ].join(';'),
  );
  return ['Date;IBAN;Sens;Montant;Devise;Libellé;Virement', ...lines].join('\n');
}

/**
 * Écran de transaction-service (Youssef) : « Relevés ».
 * - CLIENT : mouvements de ses comptes par mois, totaux et export CSV ;
 * - AGENT / ADMIN : mouvements de n'importe quel compte et lancement du job
 *   Spring Batch des relevés mensuels.
 */
@Component({
  selector: 'app-transactions',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './transactions.html',
  styleUrl: './transactions.scss',
})
export class Transactions {
  private readonly api = inject(TransactionApiService);
  private readonly accountsApi = inject(AccountApiService);
  protected readonly staff = inject(AuthService).hasRole('AGENT', 'ADMIN');

  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly filters = this.fb.group({
    iban: ['', this.staff ? [Validators.required, Validators.pattern(IBAN_PATTERN)] : []],
    month: [currentMonth()],
  });
  protected readonly batchForm = this.fb.group({
    period: [currentMonth(), [Validators.required, Validators.pattern(/^\d{4}-\d{2}$/)]],
  });

  protected accounts: Account[] = [];
  protected rows: Transaction[] = [];
  /** Le client voit ses mouvements dès l'ouverture ; l'agent après une recherche. */
  protected searched = !this.staff;
  protected loading = !this.staff;
  protected error: string | null = null;

  protected batchRunning = false;
  protected batchResult: { ok: boolean; message: string } | null = null;

  constructor() {
    if (!this.staff) {
      this.accountsApi.mine().subscribe({
        next: (accounts) => (this.accounts = accounts),
        error: () => (this.accounts = []),
      });
      this.load();
    }
  }

  protected get totalCredit(): number {
    return this.sum('CREDIT');
  }

  protected get totalDebit(): number {
    return this.sum('DEBIT');
  }

  /** Affiche la colonne compte seulement quand plusieurs comptes sont mélangés. */
  protected get showIban(): boolean {
    return !this.staff && !this.filters.controls.iban.value;
  }

  protected load(): void {
    const iban = this.filters.controls.iban.value.replace(/\s+/g, '').toUpperCase();
    this.filters.controls.iban.setValue(iban, { emitEvent: false });
    if (this.filters.invalid) {
      this.filters.markAllAsTouched();
      return;
    }
    const range = monthRange(this.filters.controls.month.value);
    const request: Observable<Transaction[]> = iban
      ? this.api.byIban(iban, range)
      : this.api.mine(range);

    this.searched = true;
    this.loading = true;
    this.error = null;
    request.subscribe({
      next: (rows) => {
        this.rows = rows;
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.rows = [];
        this.error =
          err.status === 404
            ? 'Compte introuvable.'
            : problemMessage(
                err,
                'Impossible de charger les mouvements. Vérifiez que transaction-service et la gateway sont démarrés.',
              );
        this.loading = false;
      },
    });
  }

  protected download(): void {
    const month = this.filters.controls.month.value || 'complet';
    const iban = this.filters.controls.iban.value || 'tous-comptes';
    const blob = new Blob(['\uFEFF' + toCsv(this.rows)], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `releve-${month}-${iban}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }

  protected generate(): void {
    if (this.batchForm.invalid || this.batchRunning) {
      this.batchForm.markAllAsTouched();
      return;
    }
    const period = this.batchForm.controls.period.value;
    this.batchRunning = true;
    this.batchResult = null;
    this.api.generateMonthlyStatements(period).subscribe({
      next: (job) => {
        const ok = job.status === 'COMPLETED';
        this.batchResult = {
          ok,
          message: ok
            ? `Relevés de ${period} générés (exécution n° ${job.jobExecutionId}). Chaque client est notifié.`
            : `Le job s'est terminé avec l'état ${job.status} (exécution n° ${job.jobExecutionId}).`,
        };
        this.batchRunning = false;
      },
      error: (err: HttpErrorResponse) => {
        this.batchResult = {
          ok: false,
          message: problemMessage(err, 'Le job des relevés n’a pas pu être lancé. Réessayez plus tard.'),
        };
        this.batchRunning = false;
      },
    });
  }

  protected accountLabel(account: Account): string {
    return `${ACCOUNT_TYPE_LABELS[account.type]} · ${formatIban(account.iban)}`;
  }

  protected iban(value: string): string {
    return formatIban(value);
  }

  protected money(value: number): string {
    return formatMoney(value);
  }

  protected invalid(control: 'iban' | 'period'): boolean {
    const c = control === 'iban' ? this.filters.controls.iban : this.batchForm.controls.period;
    return c.invalid && (c.touched || c.dirty);
  }

  private sum(direction: Transaction['direction']): number {
    return this.rows.filter((t) => t.direction === direction).reduce((s, t) => s + t.amount, 0);
  }
}
