import { AccountStatus, AccountType } from './api/models';

/** Montant au format français (1 234,50), indépendant de la locale Angular. */
export function formatMoney(value: number): string {
  return new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(
    value,
  );
}

/** IBAN lisible par groupes de 4 : MA64 9997 8000 ... */
export function formatIban(iban: string): string {
  return iban.replace(/(.{4})/g, '$1 ').trim();
}

export const ACCOUNT_TYPE_LABELS: Record<AccountType, string> = {
  CURRENT: 'Compte courant',
  SAVINGS: 'Compte épargne',
};

export const ACCOUNT_STATUS_LABELS: Record<AccountStatus, string> = {
  ACTIVE: 'Actif',
  BLOCKED: 'Bloqué',
  CLOSED: 'Clôturé',
};

/** Classe CSS de l'étiquette de statut (cf. styles des écrans comptes). */
export function accountStatusClass(status: AccountStatus): string {
  if (status === 'ACTIVE') {
    return 'tag tag-success';
  }
  return status === 'BLOCKED' ? 'tag tag-alert' : 'tag tag-muted';
}
