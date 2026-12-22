import { Component, inject, Input, OnChanges } from '@angular/core';
import { DatePipe } from '@angular/common';

import { AccountOperation } from '../../core/api/models';
import { AccountApiService } from '../../core/api/account-api.service';
import { formatMoney } from '../../core/format';

/**
 * Historique paginé des mouvements d'un compte.
 * Réutilisé par l'écran client « Mes comptes » et par la fiche client côté agent.
 */
@Component({
  selector: 'app-operation-list',
  imports: [DatePipe],
  template: `
    @if (loading) {
      <p class="empty">Chargement des opérations…</p>
    } @else if (error) {
      <p class="error">{{ error }}</p>
    } @else if (operations.length === 0) {
      <p class="empty">Aucune opération sur ce compte pour le moment.</p>
    } @else {
      <table class="op-table">
        <thead>
          <tr>
            <th>Date</th>
            <th>Libellé</th>
            <th class="num">Montant</th>
            <th class="num">Solde après</th>
          </tr>
        </thead>
        <tbody>
          @for (op of operations; track op.operationId) {
            <tr>
              <td class="date">{{ op.createdAt | date: 'dd/MM/yyyy HH:mm' }}</td>
              <td>{{ op.reference || (op.type === 'CREDIT' ? 'Crédit' : 'Débit') }}</td>
              <td class="num" [class.credit]="op.type === 'CREDIT'" [class.debit]="op.type === 'DEBIT'">
                {{ op.type === 'CREDIT' ? '+' : '−' }}{{ money(op.amount) }}
              </td>
              <td class="num">{{ money(op.balanceAfter) }}</td>
            </tr>
          }
        </tbody>
      </table>

      @if (totalPages > 1) {
        <div class="pagination">
          <button type="button" class="btn btn-small" [disabled]="pageNumber === 0" (click)="go(-1)">
            Précédent
          </button>
          <span>Page {{ pageNumber + 1 }} / {{ totalPages }}</span>
          <button
            type="button"
            class="btn btn-small"
            [disabled]="pageNumber >= totalPages - 1"
            (click)="go(1)"
          >
            Suivant
          </button>
        </div>
      }
    }
  `,
  styles: `
    .op-table {
      width: 100%;
      border-collapse: collapse;
      font-size: 14px;
      background: var(--color-surface);

      th {
        text-align: left;
        font-size: 12px;
        font-weight: 600;
        color: var(--color-text-muted);
        text-transform: uppercase;
        letter-spacing: 0.03em;
        padding: 8px 12px;
        border-bottom: 1px solid var(--color-border);
      }

      td {
        padding: 10px 12px;
        border-bottom: 1px solid var(--color-border);
      }

      tr:last-child td {
        border-bottom: none;
      }

      .num {
        text-align: right;
        white-space: nowrap;
        font-variant-numeric: tabular-nums;
      }

      .date {
        white-space: nowrap;
        color: var(--color-text-muted);
      }

      .credit {
        color: var(--color-accent);
        font-weight: 600;
      }

      .debit {
        font-weight: 600;
      }
    }

    .pagination {
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 16px;
      margin-top: 12px;
      font-size: 14px;
    }
  `,
})
export class OperationList implements OnChanges {
  private readonly api = inject(AccountApiService);

  @Input({ required: true }) iban!: string;
  @Input() pageSize = 10;

  protected operations: AccountOperation[] = [];
  protected pageNumber = 0;
  protected totalPages = 0;
  protected loading = true;
  protected error: string | null = null;

  /** Un nouvel IBAN (autre compte sélectionné) repart de la première page. */
  ngOnChanges(): void {
    this.pageNumber = 0;
    this.load();
  }

  /** Recharge la page courante (après une opération faite ailleurs à l'écran). */
  reload(): void {
    this.load();
  }

  protected go(delta: number): void {
    this.pageNumber += delta;
    this.load();
  }

  protected money(value: number): string {
    return formatMoney(value);
  }

  private load(): void {
    this.loading = true;
    this.error = null;
    this.api.operations(this.iban, this.pageNumber, this.pageSize).subscribe({
      next: (page) => {
        this.operations = page.content;
        this.totalPages = page.page.totalPages;
        this.loading = false;
      },
      error: () => {
        this.error = 'Impossible de charger les opérations de ce compte.';
        this.loading = false;
      },
    });
  }
}
