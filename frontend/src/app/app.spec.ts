import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Shell } from './core/layout/shell';
import { AuthService } from './core/auth/auth.service';
import { UnreadCountService } from './core/notifications/unread-count.service';

describe('Shell (coquille applicative)', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Shell],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            username: 'client1',
            fullName: 'Client Un',
            roles: ['CLIENT'],
            hasRole: () => true,
            logout: () => Promise.resolve(),
          },
        },
        { provide: UnreadCountService, useValue: { count: signal(0), refresh: () => {} } },
      ],
    }).compileComponents();
  });

  it('should show the connected user in the top bar', () => {
    const fixture = TestBed.createComponent(Shell);
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.user')?.textContent).toContain('client1');
  });

  it('should render the navigation without unread badge when count is 0', () => {
    const fixture = TestBed.createComponent(Shell);
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelectorAll('nav a').length).toBeGreaterThan(0);
    expect(compiled.querySelector('nav .badge')).toBeNull();
  });
});
