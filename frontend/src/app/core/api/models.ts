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
