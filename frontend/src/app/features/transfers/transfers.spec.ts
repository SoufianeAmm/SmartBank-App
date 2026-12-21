import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting, TestRequest } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { Transfers } from './transfers';
import { UnreadCountService } from '../../core/notifications/unread-count.service';
import { Account, Page, Transfer } from '../../core/api/models';

const SOURCE = 'MA64999780000000000000000001';
const BLOCKED = 'MA64999780000000000000000002';
const TARGET = 'MA64999780000000000000000003';

const ACCOUNTS: Account[] = [
  { id: 2, iban: BLOCKED, customerId: 1, type: 'SAVINGS', status: 'BLOCKED', balance: 50, currency: 'MAD', createdAt: '' },
  { id: 1, iban: SOURCE, customerId: 1, type: 'CURRENT', status: 'ACTIVE', balance: 1000, currency: 'MAD', createdAt: '' },
];

const TRANSFER: Transfer = {
  id: 't-1',
  sourceIban: SOURCE,
  targetIban: TARGET,
  amount: 150.25,
  currency: 'MAD',
  label: 'Loyer',
  status: 'COMPLETED',
  createdAt: '2026-12-21T10:00:00Z',
};

function page(content: Transfer[]): Page<Transfer> {
  return { content, page: { size: 10, number: 0, totalElements: content.length, totalPages: 1 } };
}

describe('Transfers (écran de transfer-service)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Transfers>;

  /** Répond aux chargements (comptes + historique) déclenchés à l'ouverture et après chaque envoi. */
  function flushReloads(history: Transfer[] = []): void {
    http.expectOne(`${environment.apiUrl}/accounts/me`).flush(ACCOUNTS);
    http.expectOne(`${environment.apiUrl}/transfers/me?page=0&size=10`).flush(page(history));
    fixture.detectChanges();
  }

  function fillAndSubmit(target = TARGET, amount = 150.25): TestRequest {
    const component = fixture.componentInstance as unknown as { form: Transfers['form']; submit(): void };
    component.form.patchValue({ targetIban: target, amount, label: 'Loyer' });
    component.submit();
    return http.expectOne(`${environment.apiUrl}/transfers`);
  }

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Transfers],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: UnreadCountService, useValue: { count: signal(0), refresh: () => {} } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Transfers);
    fixture.detectChanges();
    flushReloads([TRANSFER]);
  });

  afterEach(() => http.verify());

  it('offers only active accounts, preselects one and shows the history', () => {
    const options = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLOptionElement>('#sourceIban option'),
    ).map((o) => o.value);

    expect(options).toEqual([SOURCE]);
    expect(text()).toContain('Loyer');
    expect(text()).toContain('Effectué');
  });

  it('sends the transfer with an Idempotency-Key and confirms a completed transfer', () => {
    const request = fillAndSubmit();
    expect(request.request.headers.get('Idempotency-Key')).toBeTruthy();
    expect(request.request.body).toEqual({ sourceIban: SOURCE, targetIban: TARGET, amount: 150.25, label: 'Loyer' });

    request.flush(TRANSFER, { status: 201, statusText: 'Created' });
    flushReloads([TRANSFER]);

    expect(text()).toContain('Virement effectué');
  });

  it('normalizes an IBAN typed with spaces and lowercase letters', () => {
    const spaced = 'ma64 9997 8000 0000 0000 0000 0003';
    const request = fillAndSubmit(spaced);

    expect(request.request.body.targetIban).toBe(TARGET);
    request.flush(TRANSFER, { status: 201, statusText: 'Created' });
    flushReloads();
  });

  it('does not call the API when the IBAN is invalid', () => {
    const component = fixture.componentInstance as unknown as { form: Transfers['form']; submit(): void };
    component.form.patchValue({ targetIban: 'FR761234', amount: 10 });
    component.submit();

    http.expectNone(`${environment.apiUrl}/transfers`);
    expect(text()).toContain('IBAN invalide');
  });

  it('explains that the account was refunded when the transfer ends COMPENSATED', () => {
    fillAndSubmit().flush(
      { status: 422, detail: 'Compte introuvable', code: 'NOT_FOUND', transferId: 't-2', transferStatus: 'COMPENSATED' },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    flushReloads();

    expect(text()).toContain('votre compte a été remboursé');
  });

  it('keeps the same Idempotency-Key after a network failure, and renews it after a definitive answer', () => {
    const first = fillAndSubmit();
    const firstKey = first.request.headers.get('Idempotency-Key');
    first.error(new ProgressEvent('error'), { status: 0, statusText: 'Unknown Error' });
    flushReloads();
    expect(text()).toContain('Virement non confirmé');

    // Rejeu sans rien modifier : même clé, donc pas de risque de double virement.
    const retry = fillAndSubmit();
    expect(retry.request.headers.get('Idempotency-Key')).toBe(firstKey);
    retry.flush({ status: 422, detail: 'Solde insuffisant', code: 'INSUFFICIENT_FUNDS', transferStatus: 'FAILED' },
      { status: 422, statusText: 'Unprocessable Entity' });
    flushReloads();
    expect(text()).toContain('Solde insuffisant');

    // Résultat définitif connu : la demande suivante a une nouvelle clé.
    const next = fillAndSubmit();
    expect(next.request.headers.get('Idempotency-Key')).not.toBe(firstKey);
    next.flush(TRANSFER, { status: 201, statusText: 'Created' });
    flushReloads();
  });
});
