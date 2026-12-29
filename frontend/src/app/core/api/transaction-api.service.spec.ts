import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { TransactionApiService } from './transaction-api.service';

describe('TransactionApiService', () => {
  let service: TransactionApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TransactionApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests the connected user movements without dates when no range is given', () => {
    service.mine().subscribe();
    http.expectOne(`${environment.apiUrl}/transactions/me`).flush([]);
  });

  it('sends the date range and the IBAN for one account', () => {
    service.byIban('MA1', { from: '2026-12-01', to: '2026-12-31' }).subscribe();
    const request = http.expectOne(
      `${environment.apiUrl}/transactions?from=2026-12-01&to=2026-12-31&iban=MA1`,
    );
    expect(request.request.method).toBe('GET');
    request.flush([]);
  });

  it('launches the monthly statement job with the period', () => {
    service.generateMonthlyStatements('2026-12').subscribe();
    const request = http.expectOne(`${environment.apiUrl}/statements/monthly?period=2026-12`);
    expect(request.request.method).toBe('POST');
    request.flush({ jobExecutionId: 1, status: 'COMPLETED', period: '2026-12' });
  });
});
