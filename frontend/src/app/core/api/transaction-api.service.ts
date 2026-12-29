import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { StatementJob, Transaction } from './models';

/** Période de consultation : dates ISO (yyyy-MM-dd), bornes incluses, toutes deux facultatives. */
export interface DateRange {
  from?: string;
  to?: string;
}

/** Service Angular de transaction-service (Youssef) : historique des mouvements et relevés mensuels. */
@Injectable({ providedIn: 'root' })
export class TransactionApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/transactions`;

  /** Mouvements de tous les comptes du client connecté, du plus récent au plus ancien. */
  mine(range: DateRange = {}): Observable<Transaction[]> {
    return this.http.get<Transaction[]>(`${this.baseUrl}/me`, { params: rangeParams(range) });
  }

  /** Mouvements d'un compte : le sien pour un client (404 sinon), n'importe lequel pour AGENT / ADMIN. */
  byIban(iban: string, range: DateRange = {}): Observable<Transaction[]> {
    const params = rangeParams(range).set('iban', iban);
    return this.http.get<Transaction[]>(this.baseUrl, { params });
  }

  /** Lance le job Spring Batch des relevés du mois (AGENT / ADMIN). period au format yyyy-MM. */
  generateMonthlyStatements(period: string): Observable<StatementJob> {
    const params = new HttpParams().set('period', period);
    return this.http.post<StatementJob>(`${environment.apiUrl}/statements/monthly`, null, { params });
  }
}

function rangeParams(range: DateRange): HttpParams {
  let params = new HttpParams();
  if (range.from) {
    params = params.set('from', range.from);
  }
  if (range.to) {
    params = params.set('to', range.to);
  }
  return params;
}
