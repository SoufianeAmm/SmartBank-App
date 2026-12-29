import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { Loan, Page } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { UnreadCountService } from '../../core/notifications/unread-count.service';
import { debtRatio, Loans } from './loans';

const PENDING: Loan = {
  id: 7,
  customerId: 3,
  amount: 100000,
  durationMonths: 60,
  monthlyIncome: 10000,
  existingMonthlyDebt: 500,
  monthlyPayment: 1864.3,
  status: 'PENDING',
  createdAt: '2026-12-29T10:00:00Z',
};

function page(content: Loan[]): Page<Loan> {
  return { content, page: { size: 10, number: 0, totalElements: content.length, totalPages: 1 } };
}

describe('Crédits : taux d’endettement', () => {
  it('computes the debt ratio after the loan', () => {
    expect(debtRatio(PENDING)).toBeCloseTo(23.643, 2);
  });
});

describe('Loans (écran Crédits)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Loans>;
  type Internals = { form: Loans['form']; simulate(): void; apply(): void; decide(l: Loan, a: boolean): void; reasons: Record<number, string> };

  function setup(roles: string[]): Internals {
    TestBed.configureTestingModule({
      imports: [Loans],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasRole: (...r: string[]) => r.some((x) => roles.includes(x)) } },
        { provide: UnreadCountService, useValue: { count: signal(0), refresh: () => {} } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Loans);
    fixture.detectChanges();
    return fixture.componentInstance as unknown as Internals;
  }

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  afterEach(() => http.verify());

  it('simulates, then files the application and reloads the list', () => {
    const c = setup(['CLIENT']);
    http.expectOne(`${environment.apiUrl}/loans/me?page=0&size=10`).flush(page([]));

    c.form.patchValue({ amount: 100000, durationMonths: 60, monthlyIncome: 10000, existingMonthlyDebt: 500 });
    c.simulate();
    http.expectOne(`${environment.apiUrl}/loans/simulate`).flush({
      amount: 100000, durationMonths: 60, monthlyPayment: 1864.3, totalInterest: 11858, debtRatio: 23.64, withinConfiguredRatio: true,
    });
    expect(text()).toContain('Déposer ma demande');
    expect(text()).toContain('recevable');

    c.apply();
    http.expectOne(`${environment.apiUrl}/loans`).flush(PENDING);
    http.expectOne(`${environment.apiUrl}/loans/me?page=0&size=10`).flush(page([PENDING]));
    expect(text()).toContain('Demande n° 7 envoyée');
    expect(text()).toContain('En attente');
  });

  it('drops the simulation as soon as the amounts change', () => {
    const c = setup(['CLIENT']);
    http.expectOne(`${environment.apiUrl}/loans/me?page=0&size=10`).flush(page([]));
    c.form.patchValue({ amount: 100000, durationMonths: 60, monthlyIncome: 10000, existingMonthlyDebt: 0 });
    c.simulate();
    http.expectOne(`${environment.apiUrl}/loans/simulate`).flush({
      amount: 100000, durationMonths: 60, monthlyPayment: 1864.3, totalInterest: 11858, debtRatio: 50, withinConfiguredRatio: false,
    });
    expect(text()).toContain('peu de chances');

    c.form.patchValue({ durationMonths: 120 });
    expect(text()).not.toContain('Déposer ma demande');
  });

  it('requires a reason to reject, then sends the agent decision', () => {
    const c = setup(['AGENT']);
    http.expectOne(`${environment.apiUrl}/loans?page=0&size=10`).flush(page([PENDING]));
    expect(text()).toContain('client n° 3');
    expect(text()).not.toContain('Simulateur');

    c.decide(PENDING, false);
    expect(text()).toContain('Indiquez le motif du refus');

    c.reasons[7] = 'Revenus insuffisants';
    c.decide(PENDING, false);
    const request = http.expectOne(`${environment.apiUrl}/loans/7/decision`);
    expect(request.request.body).toEqual({ approved: false, reason: 'Revenus insuffisants' });
    request.flush({ ...PENDING, status: 'REJECTED', decisionReason: 'Revenus insuffisants', decidedAt: '2026-12-29T11:00:00Z' });
    expect(text()).toContain('Refusée');
    expect(text()).toContain('Revenus insuffisants');
  });
});
