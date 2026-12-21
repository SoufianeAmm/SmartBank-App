import { HttpClient, HttpHeaders, HttpParams, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Account, Page, Transfer, TransferRequest } from './models';

/** Service Angular de transfer-service (Soufiane) : virements et historique du client connecté. */
@Injectable({ providedIn: 'root' })
export class TransferApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/transfers`;

  /**
   * Demande un virement. La réponse complète est renvoyée pour distinguer
   * 201 (COMPLETED) de 202 (en cours, sera repris). Un refus arrive en erreur HTTP 422.
   *
   * @param idempotencyKey UUID de la demande : le même UUID renvoyé deux fois (double clic,
   *   rejeu après une coupure réseau) ne crée jamais deux virements.
   */
  create(request: TransferRequest, idempotencyKey: string): Observable<HttpResponse<Transfer>> {
    const headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });
    return this.http.post<Transfer>(this.baseUrl, request, { headers, observe: 'response' });
  }

  /** Virements demandés par l'utilisateur connecté, du plus récent au plus ancien. */
  mine(page = 0, size = 10): Observable<Page<Transfer>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<Transfer>>(`${this.baseUrl}/me`, { params });
  }

  get(id: string): Observable<Transfer> {
    return this.http.get<Transfer>(`${this.baseUrl}/${id}`);
  }

  /**
   * Comptes du client connecté (account-service), pour choisir le compte à débiter.
   * Placé ici en attendant le service Angular des comptes (Ahmed) : à déplacer vers
   * AccountApiService quand il existera.
   */
  myAccounts(): Observable<Account[]> {
    return this.http.get<Account[]>(`${environment.apiUrl}/accounts/me`);
  }
}
