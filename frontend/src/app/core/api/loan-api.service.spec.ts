import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { LoanApiService } from './loan-api.service';

describe('LoanApiService', () => {
  let service: LoanApiService;
  let http: HttpTestingController;
  const request = { amount: 100000, durationMonths: 60, monthlyIncome: 10000, existingMonthlyDebt: 0 };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(LoanApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('simulates without saving, then applies with the same body', () => {
    service.simulate(request).subscribe();
    const sim = http.expectOne(`${environment.apiUrl}/loans/simulate`);
    expect(sim.request.method).toBe('POST');
    expect(sim.request.body).toEqual(request);
    sim.flush({});

    service.apply(request).subscribe();
    const apply = http.expectOne(`${environment.apiUrl}/loans`);
    expect(apply.request.method).toBe('POST');
    expect(apply.request.body).toEqual(request);
    apply.flush({});
  });

  it('pages the client and staff lists', () => {
    service.mine(1, 5).subscribe();
    http.expectOne(`${environment.apiUrl}/loans/me?page=1&size=5`).flush({ content: [], page: {} });
    service.all().subscribe();
    http.expectOne(`${environment.apiUrl}/loans?page=0&size=10`).flush({ content: [], page: {} });
  });

  it('posts the decision of an agent', () => {
    service.decide(7, { approved: false, reason: 'Endettement trop élevé' }).subscribe();
    const decision = http.expectOne(`${environment.apiUrl}/loans/7/decision`);
    expect(decision.request.body).toEqual({ approved: false, reason: 'Endettement trop élevé' });
    decision.flush({});
  });
});
