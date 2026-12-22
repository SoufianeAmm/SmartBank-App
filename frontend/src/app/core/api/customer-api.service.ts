import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Customer, CustomerRequest, Page } from './models';

/** Service Angular de customer-service (Ahmed). */
@Injectable({ providedIn: 'root' })
export class CustomerApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/customers`;

  me(): Observable<Customer> {
    return this.http.get<Customer>(`${this.baseUrl}/me`);
  }

  /** Liste paginée ; q filtre sur nom, prénom, email ou CIN (AGENT / ADMIN). */
  list(page = 0, size = 20, q?: string): Observable<Page<Customer>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (q?.trim()) {
      params = params.set('q', q.trim());
    }
    return this.http.get<Page<Customer>>(this.baseUrl, { params });
  }

  get(id: number): Observable<Customer> {
    return this.http.get<Customer>(`${this.baseUrl}/${id}`);
  }

  create(request: CustomerRequest): Observable<Customer> {
    return this.http.post<Customer>(this.baseUrl, request);
  }

  update(id: number, request: CustomerRequest): Observable<Customer> {
    return this.http.put<Customer>(`${this.baseUrl}/${id}`, request);
  }

  /** Relie le client à son utilisateur Keycloak ("sub"), pour son accès en ligne. */
  linkKeycloakUser(id: number, keycloakUserId: string): Observable<Customer> {
    return this.http.put<Customer>(`${this.baseUrl}/${id}/keycloak-user`, { keycloakUserId });
  }
}
