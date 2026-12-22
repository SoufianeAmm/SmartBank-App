import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { Customer, CustomerRequest } from '../../core/api/models';
import { CustomerApiService } from '../../core/api/customer-api.service';
import { problemMessage } from '../../core/api/errors';

/** Mêmes règles que CustomerRequest côté customer-service. */
export const NATIONAL_ID_PATTERN = /^[A-Z]{1,2}[0-9]{4,8}$/;
export const PHONE_PATTERN = /^\+?[0-9 ]{8,15}$/;

/**
 * Écran de customer-service (Ahmed) pour AGENT / ADMIN :
 * recherche paginée des clients et création d'un nouveau dossier client.
 */
@Component({
  selector: 'app-customers',
  imports: [ReactiveFormsModule, RouterLink, DatePipe],
  templateUrl: './customers.html',
  styleUrl: './customers.scss',
})
export class Customers {
  private readonly api = inject(CustomerApiService);
  private readonly router = inject(Router);

  protected readonly search = new FormControl('', { nonNullable: true });

  protected customers: Customer[] = [];
  protected pageNumber = 0;
  protected totalPages = 0;
  protected totalElements = 0;
  protected loading = true;
  protected error: string | null = null;
  /** Texte de la dernière recherche lancée (affiché dans le résumé). */
  protected activeQuery = '';

  protected showCreate = false;
  protected creating = false;
  protected createError: string | null = null;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(80)]],
    lastName: ['', [Validators.required, Validators.maxLength(80)]],
    email: ['', [Validators.required, Validators.email]],
    nationalId: ['', [Validators.required, Validators.pattern(NATIONAL_ID_PATTERN)]],
    phone: ['', Validators.pattern(PHONE_PATTERN)],
    address: ['', Validators.maxLength(255)],
    dateOfBirth: [''],
    keycloakUserId: ['', Validators.maxLength(64)],
  });

  constructor() {
    this.load();
  }

  protected submitSearch(): void {
    this.activeQuery = this.search.value.trim();
    this.pageNumber = 0;
    this.load();
  }

  protected clearSearch(): void {
    this.search.setValue('');
    this.submitSearch();
  }

  protected previous(): void {
    if (this.pageNumber > 0) {
      this.pageNumber--;
      this.load();
    }
  }

  protected next(): void {
    if (this.pageNumber < this.totalPages - 1) {
      this.pageNumber++;
      this.load();
    }
  }

  protected toggleCreate(): void {
    this.showCreate = !this.showCreate;
    this.createError = null;
  }

  protected create(): void {
    this.normalizeNationalId();
    if (this.form.invalid || this.creating) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const request: CustomerRequest = {
      firstName: v.firstName.trim(),
      lastName: v.lastName.trim(),
      email: v.email.trim(),
      nationalId: v.nationalId,
      phone: v.phone.trim() || undefined,
      address: v.address.trim() || undefined,
      dateOfBirth: v.dateOfBirth || undefined,
      keycloakUserId: v.keycloakUserId.trim() || undefined,
    };
    this.creating = true;
    this.createError = null;
    this.api.create(request).subscribe({
      next: (customer) => {
        this.creating = false;
        this.router.navigate(['/customers', customer.id]);
      },
      error: (err: HttpErrorResponse) => {
        this.creating = false;
        this.createError = problemMessage(err, 'Le service clients ne répond pas, réessayez plus tard.');
      },
    });
  }

  protected showError(field: keyof Customers['form']['controls']): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }

  /** Le CIN est saisi sans contrainte de casse ni d'espaces. */
  private normalizeNationalId(): void {
    const control = this.form.controls.nationalId;
    const normalized = control.value.replace(/\s+/g, '').toUpperCase();
    if (normalized !== control.value) {
      control.setValue(normalized);
    }
  }

  private load(): void {
    this.loading = true;
    this.error = null;
    this.api.list(this.pageNumber, 20, this.activeQuery).subscribe({
      next: (page) => {
        this.customers = page.content;
        this.totalPages = page.page.totalPages;
        this.totalElements = page.page.totalElements;
        this.loading = false;
      },
      error: () => {
        this.customers = [];
        this.error = 'Impossible de charger les clients. Vérifiez que customer-service et la gateway sont démarrés.';
        this.loading = false;
      },
    });
  }
}
