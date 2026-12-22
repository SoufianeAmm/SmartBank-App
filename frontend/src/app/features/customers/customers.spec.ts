import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';

import { environment } from '../../../environments/environment';
import { Customer, Page } from '../../core/api/models';
import { Customers } from './customers';

const SARA: Customer = {
  id: 3,
  firstName: 'Sara',
  lastName: 'Alaoui',
  email: 'sara@mail.com',
  nationalId: 'AB123456',
  createdAt: '2026-12-01T10:00:00Z',
};

function page(content: Customer[]): Page<Customer> {
  return { content, page: { size: 20, number: 0, totalElements: content.length, totalPages: 1 } };
}

type Internals = {
  search: Customers['search'];
  form: Customers['form'];
  submitSearch(): void;
  toggleCreate(): void;
  create(): void;
};

describe('Customers (écran agent)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Customers>;
  let component: Internals;

  function text(): string {
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Customers],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Customers);
    component = fixture.componentInstance as unknown as Internals;
  });

  afterEach(() => http.verify());

  it('lists customers and searches by text', () => {
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20`).flush(page([SARA]));
    expect(text()).toContain('Alaoui Sara');
    expect(text()).toContain('1 client');

    component.search.setValue(' alaoui ');
    component.submitSearch();
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20&q=alaoui`).flush(page([]));

    expect(text()).toContain('Aucun client ne correspond à « alaoui »');
  });

  it('creates a customer with a normalized CIN and opens its file', () => {
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20`).flush(page([]));
    const navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);

    component.toggleCreate();
    component.form.patchValue({
      firstName: 'Sara',
      lastName: 'Alaoui',
      email: 'sara@mail.com',
      nationalId: 'ab 123456',
    });
    component.create();

    const request = http.expectOne(`${environment.apiUrl}/customers`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body.nationalId).toBe('AB123456');
    expect(request.request.body.phone).toBeUndefined();
    request.flush(SARA);

    expect(navigate).toHaveBeenCalledWith(['/customers', 3]);
  });

  it('does not send an invalid form', () => {
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20`).flush(page([]));

    component.toggleCreate();
    component.form.patchValue({ firstName: 'Sara', lastName: 'Alaoui', email: 'pas-un-email', nationalId: '123' });
    component.create();

    http.expectNone(`${environment.apiUrl}/customers`);
    expect(text()).toContain('Adresse email invalide');
    expect(text()).toContain('Format CIN');
  });

  it('shows the server message on a duplicate (409)', () => {
    http.expectOne(`${environment.apiUrl}/customers?page=0&size=20`).flush(page([]));

    component.toggleCreate();
    component.form.patchValue({
      firstName: 'Sara',
      lastName: 'Alaoui',
      email: 'sara@mail.com',
      nationalId: 'AB123456',
    });
    component.create();
    http
      .expectOne(`${environment.apiUrl}/customers`)
      .flush(
        { status: 409, detail: 'Un client existe déjà avec ce CIN', code: 'NATIONAL_ID_ALREADY_USED' },
        { status: 409, statusText: 'Conflict' },
      );

    expect(text()).toContain('Un client existe déjà avec ce CIN');
  });
});
