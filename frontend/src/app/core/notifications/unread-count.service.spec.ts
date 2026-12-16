import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { UnreadCountService } from './unread-count.service';
import { NotificationApiService } from '../api/notification-api.service';

describe('UnreadCountService', () => {
  let apiSpy: jasmine.SpyObj<NotificationApiService>;

  beforeEach(() => {
    apiSpy = jasmine.createSpyObj<NotificationApiService>('NotificationApiService', [
      'unreadCount',
      'me',
      'markAsRead',
    ]);
    TestBed.configureTestingModule({
      providers: [{ provide: NotificationApiService, useValue: apiSpy }],
    });
  });

  it('starts at zero before any refresh', () => {
    const service = TestBed.inject(UnreadCountService);
    expect(service.count()).toBe(0);
  });

  it('reflects the count returned by the API', () => {
    const service = TestBed.inject(UnreadCountService);
    apiSpy.unreadCount.and.returnValue({
      subscribe: ({ next }: { next: (response: { count: number }) => void }) => next({ count: 4 }),
    } as never);

    service.refresh();

    expect(service.count()).toBe(4);
  });

  it('resets to zero on API error', () => {
    const service = TestBed.inject(UnreadCountService);
    apiSpy.unreadCount.and.returnValue({
      subscribe: ({ error }: { error: () => void }) => error(),
    } as never);

    service.refresh();

    expect(service.count()).toBe(0);
  });
});
