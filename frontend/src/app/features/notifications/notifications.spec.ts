import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { Notifications } from './notifications';
import { UnreadCountService } from '../../core/notifications/unread-count.service';
import { Notification, Page } from '../../core/api/models';

describe('Notifications (écran du service notification-service)', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Notifications],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: UnreadCountService, useValue: { count: signal(0), refresh: () => {} } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('renders the notifications returned by the API', () => {
    const fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();

    const page: Page<Notification> = {
      content: [
        {
          id: 1,
          type: 'WELCOME',
          title: 'Bienvenue chez SmartBank !',
          message: 'Bonjour Sara, votre profil client a été créé.',
          reference: 'k-5',
          iban: null,
          read: false,
          emailSent: true,
          occurredAt: '2026-12-16T10:00:00Z',
        },
      ],
      page: { size: 10, number: 0, totalElements: 1, totalPages: 1 },
    };

    const request = http.expectOne(`${environment.apiUrl}/notifications/me?page=0&size=10`);
    expect(request.request.method).toBe('GET');
    request.flush(page);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Bienvenue chez SmartBank !');
    expect(compiled.textContent).toContain('Marquer comme lue');
  });

  it('shows the empty state when there is no notification', () => {
    const fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();

    const request = http.expectOne(`${environment.apiUrl}/notifications/me?page=0&size=10`);
    request.flush({
      content: [],
      page: { size: 10, number: 0, totalElements: 0, totalPages: 0 },
    } as Page<Notification>);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Aucune notification');
  });
});
