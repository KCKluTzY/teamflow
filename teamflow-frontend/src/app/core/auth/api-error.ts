import { HttpErrorResponse } from '@angular/common/http';

import { ApiProblem } from './auth.models';

export function apiProblemOf(error: unknown): ApiProblem | null {
    if(error instanceof HttpErrorResponse && typeof error.error === 'object' && error.error !== null) {
        return { ...(error.error as Partial<ApiProblem>), status: error.status};
    }
    return null;
}

export function isServerUnavailable(error: unknown): boolean {
    return error instanceof HttpErrorResponse && (error.status == 0 ||error.status >= 500);
}