import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Loan, LoanDecision, LoanSimulation, LoanSimulationRequest, Page } from './models';

/** Service Angular de loan-service : simulation, demandes de crédit et décision des conseillers. */
@Injectable({ providedIn: 'root' })
export class LoanApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/loans`;

  /** Calcule mensualité, coût total et taux d'endettement, sans rien enregistrer. */
  simulate(request: LoanSimulationRequest): Observable<LoanSimulation> {
    return this.http.post<LoanSimulation>(`${this.baseUrl}/simulate`, request);
  }

  /** Dépose une demande de crédit (CLIENT) : elle reste PENDING jusqu'à la décision d'un conseiller. */
  apply(request: LoanSimulationRequest): Observable<Loan> {
    return this.http.post<Loan>(this.baseUrl, request);
  }

  /** Demandes du client connecté, les plus récentes d'abord. */
  mine(page = 0, size = 10): Observable<Page<Loan>> {
    return this.http.get<Page<Loan>>(`${this.baseUrl}/me`, { params: pageParams(page, size) });
  }

  /** Toutes les demandes (AGENT / ADMIN), les plus récentes d'abord. */
  all(page = 0, size = 10): Observable<Page<Loan>> {
    return this.http.get<Page<Loan>>(this.baseUrl, { params: pageParams(page, size) });
  }

  /** Accepte ou refuse une demande PENDING (AGENT / ADMIN) ; 409 si elle est déjà décidée. */
  decide(id: number, decision: LoanDecision): Observable<Loan> {
    return this.http.post<Loan>(`${this.baseUrl}/${id}/decision`, decision);
  }
}

function pageParams(page: number, size: number): HttpParams {
  return new HttpParams().set('page', page).set('size', size);
}
