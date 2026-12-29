import { Component, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { interval } from 'rxjs';

import { AuthService } from '../auth/auth.service';
import { SmartbankRole } from '../auth/role.guard';
import { UnreadCountService } from '../notifications/unread-count.service';

interface NavItem {
  path: string;
  label: string;
  /** Rôles requis ; tableau vide = visible par tous les utilisateurs connectés. */
  roles: SmartbankRole[];
}

/**
 * Coquille applicative commune (lead frontend Adam) :
 * barre de navigation filtrée par rôle, badge de notifications non lues,
 * zone utilisateur et sortie de routage. Les écrans s'affichent dans <router-outlet />.
 */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly unread = inject(UnreadCountService);

  private readonly navItems: NavItem[] = [
    { path: '/', label: 'Tableau de bord', roles: [] },
    { path: 'accounts', label: 'Mes comptes', roles: ['CLIENT'] },
    { path: 'transfers', label: 'Virements', roles: ['CLIENT'] },
    { path: 'transactions', label: 'Relevés', roles: ['CLIENT', 'AGENT', 'ADMIN'] },
    { path: 'loans', label: 'Crédits', roles: ['CLIENT', 'AGENT', 'ADMIN'] },
    { path: 'customers', label: 'Clients', roles: ['AGENT', 'ADMIN'] },
    { path: 'notifications', label: 'Notifications', roles: [] },
  ];

  constructor() {
    this.unread.refresh();
    // Le badge se rafraîchit toutes les minutes en plus des appels explicites des écrans.
    interval(60_000)
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.unread.refresh());
  }

  protected get visibleNavItems(): NavItem[] {
    return this.navItems.filter((item) => item.roles.length === 0 || this.auth.hasRole(...item.roles));
  }
}
