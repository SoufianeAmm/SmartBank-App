import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Account, AccountOperation, AccountRequest, AccountStatus, Page } from './models';

/**
 * Service Angular d'account-service (Ahmed).
 * Les endpoints internes debit / credit ne sont volontairement pas exposés ici :
 * ils sont réservés à transfer-service.
 */
@Injectable({ providedIn: 'root' })
export class AccountApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/accounts`;

  /** Comptes du client connecté. */
  mine(): Observable<Account[]> {
    return this.http.get<Account[]>(`${this.baseUrl}/me`);
  }

  get(iban: string): Observable<Account> {
    return this.http.get<Account>(`${this.baseUrl}/${iban}`);
  }

  /** Mouvements d'un compte, du plus récent au plus ancien. */
  operations(iban: string, page = 0, size = 10): Observable<Page<AccountOperation>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<AccountOperation>>(`${this.baseUrl}/${iban}/operations`, { params });
  }

  /** Comptes d'un client (AGENT / ADMIN). */
  byCustomer(customerId: number, page = 0, size = 50): Observable<Page<Account>> {
    const params = new HttpParams().set('customerId', customerId).set('page', page).set('size', size);
    return this.http.get<Page<Account>>(this.baseUrl, { params });
  }

  /** Ouverture de compte (AGENT / ADMIN). */
  create(request: AccountRequest): Observable<Account> {
    return this.http.post<Account>(this.baseUrl, request);
  }

  /** Bloquer, réactiver ou clôturer un compte (AGENT / ADMIN). */
  changeStatus(iban: string, status: AccountStatus): Observable<Account> {
    return this.http.put<Account>(`${this.baseUrl}/${iban}/status`, { status });
  }
}
