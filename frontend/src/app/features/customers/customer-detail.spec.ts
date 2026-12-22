import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { Account, Customer, Page } from '../../core/api/models';
import { CustomerDetail } from './customer-detail';

const API = environment.apiUrl;
const IBAN = 'MA64999780000000000000000001';

const SARA: Customer = {
  id: 3,
  firstName: 'Sara',
  lastName: 'Alaoui',
  email: 'sara@mail.com',
  nationalId: 'AB123456',
  createdAt: '2026-12-01T10:00:00Z',
};

const ACTIVE: Account = {
  id: 1,
  iban: IBAN,
  customerId: 3,
  type: 'CURRENT',
  status: 'ACTIVE',
  balance: 0,
  currency: 'MAD',
  createdAt: '',
};

function page(content: Account[]): Page<Account> {
  return { content, page: { size: 50, number: 0, totalElements: content.length, totalPages: 1 } };
}

type Internals = {
  openForm: CustomerDetail['openForm'];
  linkForm: CustomerDetail['linkForm'];
  openAccount(): void;
  linkUser(): void;
  block(a: Account): void;
  close(a: Account): void;
};

describe('CustomerDetail (fiche client agent)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CustomerDetail>;
  let component: Internals;

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function loadPage(accounts: Account[] = [ACTIVE]): void {
    http.expectOne(`${API}/customers/3`).flush(SARA);
    http.expectOne(`${API}/accounts?customerId=3&page=0&size=50`).flush(page(accounts));
    fixture.detectChanges();
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CustomerDetail],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '3' }) } } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(CustomerDetail);
    component = fixture.componentInstance as unknown as Internals;
  });

  afterEach(() => http.verify());

  it('shows the profile and the accounts of the customer', () => {
    loadPage();

    expect(text()).toContain('Sara Alaoui');
    expect(text()).toContain('AB123456');
    expect(text()).toContain('MA64 9997 8000');
    expect(text()).toContain('Actif');
  });

  it('opens an account with an initial deposit and reloads the list', () => {
    loadPage([]);
    expect(text()).toContain('pas encore de compte');

    component.openForm.setValue({ type: 'SAVINGS', initialDeposit: 500 });
    component.openAccount();

    const create = http.expectOne(`${API}/accounts`);
    expect(create.request.body).toEqual({ customerId: 3, type: 'SAVINGS', initialDeposit: 500 });
    create.flush({ ...ACTIVE, type: 'SAVINGS', balance: 500 });
    http.expectOne(`${API}/accounts?customerId=3&page=0&size=50`).flush(page([{ ...ACTIVE, type: 'SAVINGS', balance: 500 }]));

    expect(text()).toContain('Compte épargne ouvert');
  });

  it('blocks an account', () => {
    loadPage();

    component.block(ACTIVE);
    const request = http.expectOne(`${API}/accounts/${IBAN}/status`);
    expect(request.request.body).toEqual({ status: 'BLOCKED' });
    request.flush({ ...ACTIVE, status: 'BLOCKED' });

    expect(text()).toContain('Compte bloqué');
    expect(text()).toContain('Réactiver');
  });

  it('asks for confirmation before closing an account', () => {
    loadPage();

    component.close(ACTIVE);
    http.expectNone(`${API}/accounts/${IBAN}/status`);
    expect(text()).toContain('Clôture définitive ?');

    component.close(ACTIVE);
    const request = http.expectOne(`${API}/accounts/${IBAN}/status`);
    expect(request.request.body).toEqual({ status: 'CLOSED' });
    request.flush({ ...ACTIVE, status: 'CLOSED' });

    expect(text()).toContain('Clôturé');
  });

  it('shows the business error when the balance is not zero (422)', () => {
    loadPage();

    component.close(ACTIVE);
    component.close(ACTIVE);
    http
      .expectOne(`${API}/accounts/${IBAN}/status`)
      .flush(
        { status: 422, detail: 'Le solde doit être nul pour clôturer le compte', code: 'BALANCE_NOT_ZERO' },
        { status: 422, statusText: 'Unprocessable Entity' },
      );

    expect(text()).toContain('Le solde doit être nul');
  });

  it('links the online access to a Keycloak user', () => {
    loadPage();

    component.linkForm.setValue({ keycloakUserId: ' kc-123 ' });
    component.linkUser();
    const request = http.expectOne(`${API}/customers/3/keycloak-user`);
    expect(request.request.body).toEqual({ keycloakUserId: 'kc-123' });
    request.flush(SARA);

    expect(text()).toContain('Accès en ligne relié');
  });
});
