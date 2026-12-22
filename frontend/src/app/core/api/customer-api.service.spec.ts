import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { CustomerApiService } from './customer-api.service';

describe('CustomerApiService', () => {
  let service: CustomerApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CustomerApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends the trimmed search text only when there is one', () => {
    const empty = { content: [], page: { size: 20, number: 0, totalElements: 0, totalPages: 0 } };

    service.list(0, 20, '  ').subscribe();
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20`).flush(empty);

    service.list(0, 20, ' alaoui ').subscribe();
    const request = http.expectOne(`${environment.apiUrl}/customers?page=0&size=20&q=alaoui`);
    expect(request.request.params.get('q')).toBe('alaoui');
    request.flush(empty);
  });

  it('links a customer to a Keycloak user', () => {
    service.linkKeycloakUser(3, 'kc-1').subscribe();
    const request = http.expectOne(`${environment.apiUrl}/customers/3/keycloak-user`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ keycloakUserId: 'kc-1' });
    request.flush({});
  });
});
