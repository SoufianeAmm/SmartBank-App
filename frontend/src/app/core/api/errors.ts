import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from './models';

/**
 * Message lisible tiré d'une erreur ProblemDetail (format commun à tous les services) :
 * erreurs de validation champ par champ, sinon "detail", sinon le message de repli.
 */
export function problemMessage(err: HttpErrorResponse, fallback: string): string {
  if (err.status === 0 || err.status >= 500) {
    return fallback;
  }
  const problem = (err.error ?? {}) as Partial<ApiError>;
  if (problem.errors && Object.keys(problem.errors).length > 0) {
    return Object.values(problem.errors).join(' · ');
  }
  return problem.detail ?? fallback;
}
