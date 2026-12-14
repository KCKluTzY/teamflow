import { WritableSignal, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';

import { authGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('authGuard', () => {
    let isAuthenticated: WritableSignal<boolean>;

    beforeEach(() => {
        isAuthenticated = signal(false);
        TestBed.configureTestingModule({
            providers: [provideRouter([]), { provide: AuthService, useValue: { isAuthenticated}}],
        });
    });

    const run = () =>
        TestBed.runInInjectionContext(()=>
        authGuard({} as ActivatedRouteSnapshot, { url: '/projects/1'} as RouterStateSnapshot),
    );

    it('lets an authenticated user through', () => {
        isAuthenticated.set(true);

        expect(run()).toBe(true);
    });

    it('redirects an anonymous visitor to /login and remembers the requested page', () =>{
        const result = run();

        expect(result).toBeInstanceOf(UrlTree);
        expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/login?returnUrl=%2Fprojects%2F1');
    });
});