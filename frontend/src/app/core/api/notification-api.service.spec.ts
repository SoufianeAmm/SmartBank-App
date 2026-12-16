import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../../environments/environment';
import { NotificationApiService } from './notification-api.service';
import { Page } from './models';

describe('NotificationApiService', () => {
  let service: NotificationApiService;
  let http: HttpTestingController;
  const baseUrl = `${environment.apiUrl}/notifications`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(NotificationApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests the paged notification list of the connected client', () => {
    const emptyPage: Page<never> = {
      content: [],
      page: { size: 10, number: 0, totalElements: 0, totalPages: 0 },
    };

    service.me(0, 10).subscribe((page) => expect(page.content).toEqual([]));

    const request = http.expectOne(`${baseUrl}/me?page=0&size=10`);
    expect(request.request.method).toBe('GET');
    request.flush(emptyPage);
  });

  it('requests the unread counter', () => {
    service.unreadCount().subscribe((response) => expect(response.count).toBe(2));

    const request = http.expectOne(`${baseUrl}/me/unread-count`);
    expect(request.request.method).toBe('GET');
    request.flush({ count: 2 });
  });

  it('marks a notification as read with PUT', () => {
    service.markAsRead(7).subscribe((notification) => expect(notification.read).toBeTrue());

    const request = http.expectOne(`${baseUrl}/7/read`);
    expect(request.request.method).toBe('PUT');
    request.flush({ id: 7, read: true });
  });
});
