/** Format de page renvoyé par Spring Data (serialization-mode: via-dto). */
export interface Page<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

/** Format d'erreur commun (ProblemDetail RFC 7807) renvoyé par tous les services. */
export interface ApiError {
  status: number;
  detail: string;
  code?: string;
  errors?: Record<string, string>;
}

export interface Customer {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  nationalId: string;
  phone?: string;
  address?: string;
  dateOfBirth?: string;
  createdAt: string;
}

export type CustomerRequest = Omit<Customer, 'id' | 'createdAt'> & { keycloakUserId?: string };

/** Types de notifications renvoyés par notification-service (NotificationType côté Java). */
export type NotificationType =
  | 'WELCOME'
  | 'ACCOUNT_CREATED'
  | 'TRANSFER_COMPLETED'
  | 'TRANSFER_FAILED'
  | 'LOAN_DECIDED'
  | 'STATEMENT_GENERATED';

/** Notification du client connecté (GET /api/notifications/me). */
export interface Notification {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  reference?: string | null;
  iban?: string | null;
  read: boolean;
  emailSent: boolean;
  occurredAt: string;
}

/** Compteur de notifications non lues (GET /api/notifications/me/unread-count). */
export interface UnreadCount {
  count: number;
}

/** Types et statuts de compte (AccountType / AccountStatus côté Java). */
export type AccountType = 'CURRENT' | 'SAVINGS';
export type AccountStatus = 'ACTIVE' | 'BLOCKED' | 'CLOSED';

/** Compte bancaire (account-service : GET /api/accounts/me, /{iban}, ?customerId=). */
export interface Account {
  id: number;
  iban: string;
  customerId: number;
  type: AccountType;
  status: AccountStatus;
  balance: number;
  currency: string;
  createdAt: string;
}

/** Corps de POST /api/accounts (ouverture de compte par un agent). */
export interface AccountRequest {
  customerId: number;
  type: AccountType;
  initialDeposit?: number;
}

/** Mouvement sur un compte (GET /api/accounts/{iban}/operations). */
export interface AccountOperation {
  operationId: string;
  iban: string;
  type: 'DEBIT' | 'CREDIT';
  amount: number;
  balanceAfter: number;
  reference?: string | null;
  createdAt: string;
}

/**
 * États de la saga de virement (transfer-service) :
 * PENDING → DEBITED → COMPLETED, ou FAILED (refus avant débit),
 * ou COMPENSATING → COMPENSATED (débit fait puis remboursé car le crédit a échoué).
 */
export type TransferStatus =
  | 'PENDING'
  | 'DEBITED'
  | 'COMPLETED'
  | 'FAILED'
  | 'COMPENSATING'
  | 'COMPENSATED';

/** Corps de POST /api/transfers (l'Idempotency-Key part en en-tête). */
export interface TransferRequest {
  sourceIban: string;
  targetIban: string;
  amount: number;
  label?: string;
}

/** Virement (201 / 202 de POST /api/transfers, GET /api/transfers/me et /{id}). */
export interface Transfer {
  id: string;
  sourceIban: string;
  targetIban: string;
  amount: number;
  currency: string;
  label?: string | null;
  status: TransferStatus;
  failureCode?: string | null;
  failureReason?: string | null;
  createdAt: string;
  updatedAt?: string | null;
}

/** 422 de POST /api/transfers : ProblemDetail + id et état final du virement refusé. */
export interface TransferProblem extends ApiError {
  transferId?: string;
  transferStatus?: TransferStatus;
}
