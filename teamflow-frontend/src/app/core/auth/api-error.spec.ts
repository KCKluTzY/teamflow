import { HttpErrorResponse } from '@angular/common/http';

import { apiProblemOf, isServerUnavailable } from './api-error';

describe('apiProblemOf', () => {
    it('extracts the problem returned by the API', () => {
        const error = new HttpErrorResponse({
        status: 409,
        error: { code: 'EMAIL_ALREADY_USED', title: 'Conflict' },
        });

        expect(apiProblemOf(error)).toEqual({ code: 'EMAIL_ALREADY_USED', title: 'Conflict', status: 409 });
    });

    it('takes the status from the HTTP response, not from the body', ()=> {
        const error = new HttpErrorResponse({ status: 401, error: { status: 200}});
        expect(apiProblemOf(error)?.status).toBe(401);
    });

    it('returns null when the body is not an object (HTML error page from a proxy...)', () => {
    const error = new HttpErrorResponse({ status: 502, error: '<html>Bad gateway</html>' });

    expect(apiProblemOf(error)).toBeNull();
  });

    it('returns null for anything that is not an HTTP error', ()=> {
        expect(apiProblemOf(new Error('boom'))).toBeNull();
    });
});

describe('isServerUnavailable', ()=> {
    it.each([0, 500, 503])('is true for status %i', (status)=> {
        expect(isServerUnavailable(new HttpErrorResponse({status}))).toBe(true);
    });

    it.each([400, 401, 409])('is false for status %i', (status)=> {
        expect(isServerUnavailable(new HttpErrorResponse({status}))).toBe(false);
    });
});