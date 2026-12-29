import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { environment } from '../../../environments/environment';
import { Transaction } from '../../core/api/models';
import { AuthService } from '../../core/auth/auth.service';
import { currentMonth, monthRange, toCsv, Transactions } from './transactions';

const ROWS: Transaction[] = [
  { id: 2, transferId: 't-2', iban: 'MA1', direction: 'CREDIT', amount: 500, currency: 'MAD', label: 'Salaire', occurredAt: '2026-12-20T10:00:00Z' },
  { id: 1, transferId: 't-1', iban: 'MA1', direction: 'DEBIT', amount: 120.5, currency: 'MAD', label: 'Loyer; décembre', occurredAt: '2026-12-02T10:00:00Z' },
];

describe('Relevés : fonctions utilitaires', () => {
  it('computes month bounds, including February and leap years', () => {
    expect(monthRange('2026-12')).toEqual({ from: '2026-12-01', to: '2026-12-31' });
    expect(monthRange('2028-02')).toEqual({ from: '2028-02-01', to: '2028-02-29' });
    expect(monthRange('')).toEqual({});
    expect(currentMonth(new Date(2026, 0, 5))).toBe('2026-01');
  });

  it('exports a French CSV with signed amounts and escaped labels', () => {
    const csv = toCsv(ROWS).split('\n');
    expect(csv[0]).toBe('Date;IBAN;Sens;Montant;Devise;Libellé;Virement');
    expect(csv[1]).toContain(';Crédit;500,00;MAD;Salaire;t-2');
    expect(csv[2]).toContain(';Débit;-120,50;MAD;"Loyer; décembre";t-1');
  });
});

describe('Transactions (écran Relevés)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Transactions>;

  function setup(roles: string[]): void {
    TestBed.configureTestingModule({
      imports: [Transactions],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { hasRole: (...r: string[]) => r.some((x) => roles.includes(x)) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Transactions);
    fixture.detectChanges();
  }

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  afterEach(() => http.verify());

  it('shows the client movements of the current month with totals', () => {
    setup(['CLIENT']);
    http.expectOne(`${environment.apiUrl}/accounts/me`).flush([]);
    const range = monthRange(currentMonth());
    http.expectOne(`${environment.apiUrl}/transactions/me?from=${range.from}&to=${range.to}`).flush(ROWS);

    const page = text();
    expect(page).toContain('2 mouvements');
    expect(page).toContain('Salaire');
    expect(page.replace(/\s/g, ' ')).toContain('+ 500,00 MAD');
    expect(page.replace(/\s/g, ' ')).toContain('379,50 MAD');
  });

  it('lets an agent search an account and launch the monthly job', () => {
    setup(['AGENT']);
    expect(text()).toContain('Relevés mensuels');

    const component = fixture.componentInstance as unknown as {
      filters: Transactions['filters'];
      load(): void;
      generate(): void;
    };
    component.filters.patchValue({ iban: 'ma64 9997 8000 0000 0000 0000 0001', month: '' });
    component.load();
    http
      .expectOne(`${environment.apiUrl}/transactions?iban=MA64999780000000000000000001`)
      .flush([]);
    expect(text()).toContain('Aucun mouvement');

    component.generate();
    http
      .expectOne((r) => r.url === `${environment.apiUrl}/statements/monthly`)
      .flush({ jobExecutionId: 3, status: 'COMPLETED', period: currentMonth() });
    expect(text()).toContain('exécution n° 3');
  });
});
