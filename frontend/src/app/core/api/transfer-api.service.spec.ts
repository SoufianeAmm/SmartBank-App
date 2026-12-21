import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { TransferApiService } from './transfer-api.service';

describe('TransferApiService', () => {
  let service: TransferApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TransferApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends the Idempotency-Key header and exposes the HTTP status (201 vs 202)', () => {
    let status = 0;
    service
      .create({ sourceIban: 'MA1', targetIban: 'MA2', amount: 10 }, 'key-123')
      .subscribe((response) => (status = response.status));

    const request = http.expectOne(`${environment.apiUrl}/transfers`);
    expect(request.request.method).toBe('POST');
    expect(request.request.headers.get('Idempotency-Key')).toBe('key-123');
    expect(request.request.body).toEqual({ sourceIban: 'MA1', targetIban: 'MA2', amount: 10 });
    request.flush({ id: 't-1', status: 'DEBITED' }, { status: 202, statusText: 'Accepted' });

    expect(status).toBe(202);
  });

  it('requests the paginated history of the connected user', () => {
    service.mine(2, 5).subscribe();

    const request = http.expectOne(`${environment.apiUrl}/transfers/me?page=2&size=5`);
    expect(request.request.method).toBe('GET');
    request.flush({ content: [], page: { size: 5, number: 2, totalElements: 0, totalPages: 0 } });
  });
});
