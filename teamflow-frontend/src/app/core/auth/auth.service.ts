import { HttpClient, HttpErrorResponse } from "@angular/common/http";
import { Injectable, computed, inject, signal } from '@angular/core';
import {Observable, catchError, defer, finalize, firstValueFrom, from, map, of, shareReplay, switchMap, tap, throwError} from 'rxjs';

import { AccessTokenResponse, AuthStatus, LoginRequest, RegisterRequest, User } from './auth.models';

const AUTH_URL = '/api/auth';
const ME_URL = '/api/users/me';
const REFRESH_LOCK_NAME = 'teamflow-token-refresh';

@Injectable({ providedIn: 'root'})
export class AuthService {
    private readonly http = inject(HttpClient);
    
    private readonly _accessToken = signal<string | null>(null);
    private readonly _currentUser = signal<User | null>(null);
    private readonly _status = signal<AuthStatus>('unknown')
    private refreshInFlight: Observable<string> | null = null;
    private readonly _sessionExpired = signal(false);

    readonly accessToken = this._accessToken.asReadonly();
    readonly currentUser = this._currentUser.asReadonly();
    readonly status = this._status.asReadonly();
    readonly sessionExpired = this._sessionExpired.asReadonly();

    readonly isAuthenticated = computed(() => this._status() === 'authenticated');

    register(request: RegisterRequest) : Observable<User> { 
        return this.http.post<User>(`${AUTH_URL}/register`, request);
    }

    login(request: LoginRequest): Observable<User> {
        return this.http.post<AccessTokenResponse>(`${AUTH_URL}/login`, request).pipe(
            tap((response) => this._accessToken.set(response.accessToken)),
            switchMap(() => this.loadProfile()),
            catchError((error: unknown) => {
                this.clearSession();
                return throwError(() => error);
            }),
        );
    }

    refresh(): Observable<string> {
    if (!this.refreshInFlight) {
      this.refreshInFlight = this.refreshAcrossTabs().pipe(
        finalize(() => (this.refreshInFlight = null)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.refreshInFlight;
  }

  private refreshAcrossTabs(): Observable<string> {
    const locks = typeof navigator === 'undefined' ? undefined : navigator.locks;
    if (!locks) {
      return this.requestRefresh();
    }
    return defer(() =>
      from(locks.request(REFRESH_LOCK_NAME, () => firstValueFrom(this.requestRefresh()))),
    );
  }

  private requestRefresh(): Observable<string> {
    return this.http.post<AccessTokenResponse>(`${AUTH_URL}/refresh`, null).pipe(
      map((response) => response.accessToken),
      tap((token) => this._accessToken.set(token)),
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401) {
            const wasAuthenticated = this._status() === 'authenticated';
            this.clearSession();
            if (wasAuthenticated) {
                this._sessionExpired.set(true);
          }
        }
        return throwError(() => error);
      }),
        );
    }

    restoreSession(): Observable<boolean>{
        return this.refresh().pipe(
            switchMap(() => this.loadProfile()),
            map(() => true),
            catchError(() => {
                this.clearSession();
                return of(false);
            }),
        );
    }

    logout(): Observable<void> {
        return this.http.post<void>(`${AUTH_URL}/logout`, null).pipe(
            catchError((): Observable<void> => of(undefined)),
            tap(() => this.clearSession()),
        );
    }

    private loadProfile(): Observable<User> {
        return this.http.get<User>(ME_URL).pipe(
            tap((user) => {
                this._currentUser.set(user);
                this._status.set('authenticated');
                this._sessionExpired.set(false);
            }),
        );
    }

    private clearSession(): void {
        this._accessToken.set(null);
        this._currentUser.set(null);
        this._status.set('anonymous');
    }

}