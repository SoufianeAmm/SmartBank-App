import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { Account, AccountOperation, Page } from '../../core/api/models';
import { Accounts } from './accounts';

const CURRENT = 'MA64999780000000000000000001';
const SAVINGS = 'MA64999780000000000000000002';

const ACCOUNTS: Account[] = [
  { id: 2, iban: SAVINGS, customerId: 1, type: 'SAVINGS', status: 'BLOCKED', balance: 250, currency: 'MAD', createdAt: '' },
  { id: 1, iban: CURRENT, customerId: 1, type: 'CURRENT', status: 'ACTIVE', balance: 1000.5, currency: 'MAD', createdAt: '' },
];

const OPERATION: AccountOperation = {
  operationId: 'op-1',
  iban: CURRENT,
  type: 'DEBIT',
  amount: 150.25,
  balanceAfter: 1000.5,
  reference: 'Loyer',
  createdAt: '2026-12-21T10:00:00Z',
};

function page<T>(content: T[]): Page<T> {
  return { content, page: { size: 10, number: 0, totalElements: content.length, totalPages: 1 } };
}

describe('Accounts (écran Mes comptes)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Accounts>;

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Accounts],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Accounts);
  });

  afterEach(() => http.verify());

  it('shows every account, the total balance, and the operations of the first active account', () => {
    http.expectOne(`${environment.apiUrl}/accounts/me`).flush(ACCOUNTS);
    fixture.detectChanges();
    http.expectOne(`${environment.apiUrl}/accounts/${CURRENT}/operations?page=0&size=10`).flush(page([OPERATION]));

    const content = text();
    expect(content).toContain('Compte courant');
    expect(content).toContain('Compte épargne');
    expect(content).toContain('Bloqué');
    expect(content).toContain('MA64 9997 8000');
    expect(content).toMatch(/1\s250,50 MAD/); // total 1000,50 + 250
    expect(content).toContain('Loyer');
    expect(content).toMatch(/−150,25/);
  });

  it('loads the history of another account when it is selected and warns if it is blocked', () => {
    http.expectOne(`${environment.apiUrl}/accounts/me`).flush(ACCOUNTS);
    fixture.detectChanges();
    http.expectOne(`${environment.apiUrl}/accounts/${CURRENT}/operations?page=0&size=10`).flush(page([]));

    const cards = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.account-card');
    cards[0].click(); // compte épargne bloqué
    fixture.detectChanges();
    http.expectOne(`${environment.apiUrl}/accounts/${SAVINGS}/operations?page=0&size=10`).flush(page([]));

    expect(text()).toContain('Ce compte est bloqué');
    expect(cards[0].getAttribute('aria-pressed')).toBe('true');
  });

  it('explains a missing customer profile (404)', () => {
    http
      .expectOne(`${environment.apiUrl}/accounts/me`)
      .flush({ code: 'NOT_FOUND' }, { status: 404, statusText: 'Not Found' });

    expect(text()).toContain('pas encore relié à un dossier client');
  });

  it('shows an empty state when the customer has no account', () => {
    http.expectOne(`${environment.apiUrl}/accounts/me`).flush([]);

    expect(text()).toContain('Aucun compte pour le moment');
    expect(text()).not.toContain('Faire un virement');
  });
});
