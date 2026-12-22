import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { AccountApiService } from './account-api.service';

const IBAN = 'MA64999780000000000000000001';

describe('AccountApiService', () => {
  let service: AccountApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AccountApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads the accounts of the connected customer', () => {
    service.mine().subscribe();
    const request = http.expectOne(`${environment.apiUrl}/accounts/me`);
    expect(request.request.method).toBe('GET');
    request.flush([]);
  });

  it('requests the paginated operations of an account', () => {
    service.operations(IBAN, 1, 5).subscribe();
    const request = http.expectOne(`${environment.apiUrl}/accounts/${IBAN}/operations?page=1&size=5`);
    expect(request.request.method).toBe('GET');
    request.flush({
      content: [],
      page: { size: 5, number: 1, totalElements: 0, totalPages: 0 },
    });
  });

  it('lists the accounts of a customer for an agent', () => {
    service.byCustomer(7).subscribe();
    const request = http.expectOne(`${environment.apiUrl}/accounts?customerId=7&page=0&size=50`);
    expect(request.request.method).toBe('GET');
    request.flush({ content: [], page: { size: 50, number: 0, totalElements: 0, totalPages: 0 } });
  });

  it('opens an account and changes its status', () => {
    service.create({ customerId: 7, type: 'SAVINGS', initialDeposit: 100 }).subscribe();
    const create = http.expectOne(`${environment.apiUrl}/accounts`);
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual({ customerId: 7, type: 'SAVINGS', initialDeposit: 100 });
    create.flush({});

    service.changeStatus(IBAN, 'BLOCKED').subscribe();
    const status = http.expectOne(`${environment.apiUrl}/accounts/${IBAN}/status`);
    expect(status.request.method).toBe('PUT');
    expect(status.request.body).toEqual({ status: 'BLOCKED' });
    status.flush({});
  });
});
