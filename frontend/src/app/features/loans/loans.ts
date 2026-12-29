import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { problemMessage } from '../../core/api/errors';
import { LoanApiService } from '../../core/api/loan-api.service';
import { Loan, LoanSimulation, LoanSimulationRequest, LoanStatus } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';
import { formatMoney } from '../../core/format';

/** Mêmes limites que loan-service.yml (smartbank.loans.*). */
export const MAX_DURATION_MONTHS = 300;
export const MAX_DEBT_RATIO = 33;

const AMOUNT = [Validators.required, Validators.min(1000), Validators.max(5_000_000)];

export const LOAN_STATUS_LABELS: Record<LoanStatus, string> = {
  PENDING: 'En attente',
  APPROVED: 'Acceptée',
  REJECTED: 'Refusée',
};

/** Taux d'endettement après crédit, en % : (dettes + mensualité) / revenu. */
export function debtRatio(loan: Loan): number {
  return ((loan.existingMonthlyDebt + loan.monthlyPayment) * 100) / loan.monthlyIncome;
}

/**
 * Écran de loan-service : « Crédits ».
 * - CLIENT : simulateur, dépôt d'une demande et suivi de ses demandes ;
 * - AGENT / ADMIN : toutes les demandes, acceptation ou refus motivé des demandes en attente.
 */
@Component({
  selector: 'app-loans',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './loans.html',
  styleUrl: './loans.scss',
})
export class Loans {
  private readonly api = inject(LoanApiService);
  private readonly unread = inject(UnreadCountService);
  protected readonly staff = inject(AuthService).hasRole('AGENT', 'ADMIN');

  protected readonly maxDuration = MAX_DURATION_MONTHS;
  protected readonly maxRatio = MAX_DEBT_RATIO;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    amount: [null as number | null, AMOUNT],
    durationMonths: [
      null as number | null,
      [Validators.required, Validators.min(6), Validators.max(MAX_DURATION_MONTHS), Validators.pattern(/^\d+$/)],
    ],
    monthlyIncome: [null as number | null, [Validators.required, Validators.min(1)]],
    existingMonthlyDebt: [0 as number | null, [Validators.required, Validators.min(0)]],
  });

  protected simulation: LoanSimulation | null = null;
  protected busy = false;
  protected notice: { ok: boolean; message: string } | null = null;

  protected loans: Loan[] = [];
  protected pageNumber = 0;
  protected totalPages = 0;
  protected loading = true;
  protected listError: string | null = null;

  /** Motif saisi par le conseiller, par demande. */
  protected reasons: Partial<Record<number, string>> = {};
  protected deciding: number | null = null;
  protected decisionError: Record<number, string> = {};

  constructor() {
    // Une simulation ne vaut que pour les montants affichés : toute modification l'annule.
    this.form.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => (this.simulation = null));
    this.load();
  }

  protected simulate(): void {
    if (this.form.invalid || this.busy) {
      this.form.markAllAsTouched();
      return;
    }
    this.run('simulate');
  }

  protected apply(): void {
    if (this.form.invalid || this.busy || !this.simulation) {
      return;
    }
    this.run('apply');
  }

  protected decide(loan: Loan, approved: boolean): void {
    const reason = (this.reasons[loan.id] ?? '').trim();
    if (!approved && !reason) {
      this.decisionError = { ...this.decisionError, [loan.id]: 'Indiquez le motif du refus.' };
      return;
    }
    this.deciding = loan.id;
    this.decisionError = { ...this.decisionError, [loan.id]: '' };
    this.api.decide(loan.id, { approved, reason: reason || undefined }).subscribe({
      next: (updated) => {
        this.loans = this.loans.map((l) => (l.id === updated.id ? updated : l));
        this.deciding = null;
      },
      error: (err: HttpErrorResponse) => {
        this.decisionError = {
          ...this.decisionError,
          [loan.id]: problemMessage(err, 'La décision n’a pas pu être enregistrée. Réessayez.'),
        };
        this.deciding = null;
        if (err.status === 409) {
          this.load();
        }
      },
    });
  }

  protected setReason(id: number, event: Event): void {
    this.reasons[id] = (event.target as HTMLInputElement).value;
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

  protected statusLabel(status: LoanStatus): string {
    return LOAN_STATUS_LABELS[status];
  }

  protected statusClass(status: LoanStatus): string {
    return status === 'APPROVED' ? 'tag tag-success' : status === 'REJECTED' ? 'tag tag-alert' : 'tag tag-pending';
  }

  protected ratio(loan: Loan): string {
    return formatMoney(debtRatio(loan));
  }

  protected overRatio(loan: Loan): boolean {
    return debtRatio(loan) > MAX_DEBT_RATIO;
  }

  protected money(value: number): string {
    return formatMoney(value);
  }

  protected invalid(field: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }

  private run(action: 'simulate' | 'apply'): void {
    const v = this.form.getRawValue();
    const request: LoanSimulationRequest = {
      amount: Number(v.amount),
      durationMonths: Number(v.durationMonths),
      monthlyIncome: Number(v.monthlyIncome),
      existingMonthlyDebt: Number(v.existingMonthlyDebt ?? 0),
    };
    this.busy = true;
    this.notice = null;
    if (action === 'simulate') {
      this.api.simulate(request).subscribe({
        next: (result) => {
          this.simulation = result;
          this.busy = false;
        },
        error: (err: HttpErrorResponse) => this.fail(err, 'La simulation est indisponible pour le moment.'),
      });
      return;
    }
    this.api.apply(request).subscribe({
      next: (loan) => {
        this.notice = {
          ok: true,
          message: `Demande n° ${loan.id} envoyée : ${this.money(loan.amount)} MAD sur ${loan.durationMonths} mois. Un conseiller va l’étudier, vous serez notifié de sa décision.`,
        };
        this.simulation = null;
        this.form.reset({ amount: null, durationMonths: null, monthlyIncome: null, existingMonthlyDebt: 0 });
        this.busy = false;
        this.pageNumber = 0;
        this.load();
        this.unread.refresh();
      },
      error: (err: HttpErrorResponse) => this.fail(err, 'La demande n’a pas pu être envoyée. Réessayez plus tard.'),
    });
  }

  private fail(err: HttpErrorResponse, fallback: string): void {
    this.notice = { ok: false, message: problemMessage(err, fallback) };
    this.busy = false;
  }

  private load(): void {
    this.loading = true;
    this.listError = null;
    const request = this.staff ? this.api.all(this.pageNumber, 10) : this.api.mine(this.pageNumber, 10);
    request.subscribe({
      next: (page) => {
        this.loans = page.content;
        this.totalPages = page.page.totalPages;
        this.loading = false;
      },
      error: () => {
        this.listError = 'Impossible de charger les demandes. Vérifiez que loan-service et la gateway sont démarrés.';
        this.loading = false;
      },
    });
  }
}
