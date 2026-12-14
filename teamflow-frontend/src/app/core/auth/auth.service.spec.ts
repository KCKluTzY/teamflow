import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { vi } from 'vitest';


import { AuthService } from './auth.service';
import { User } from './auth.models';

const USER: User = { id: 'u1', email:'a@b.fr', firstName: 'Marie', lastName: 'Test'};
const TOKEN_RESPONSE = { accessToken: 'token-1', tokenType: 'Bearer', expiresIn: 900 };

describe('AuthService', () => {
    let service: AuthService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [provideHttpClient(), provideHttpClientTesting()],
        });
        service = TestBed.inject(AuthService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    function logIn(): void {
        service.login({email: USER.email, password: 'secret'}).subscribe();
        http.expectOne('/api/auth/login').flush(TOKEN_RESPONSE);
        http.expectOne('/api/users/me').flush(USER);
    }

    it('starts in an unknown state, without token or user' , () => {
        expect(service.status()).toBe('unknown');
        expect(service.accessToken()).toBeNull();
        expect(service.currentUser()).toBeNull();
        expect(service.isAuthenticated()).toBe(false);
    });

    it('login keeps the access token in memory and loads the profile', () => {
        logIn();

        expect(service.accessToken()).toBe('token-1');
        expect(service.currentUser()).toEqual(USER);
        expect(service.status()).toBe('authenticated');
        expect(service.isAuthenticated()).toBe(true);
    });

    it('login with wrong credentials rethrows the API error and statys anonymous', () => {
        let error: HttpErrorResponse | undefined;
        service
            .login({ email: USER.email, password: 'wrong'})
            .subscribe({error: (e: HttpErrorResponse) => (error = e)});

        http
            .expectOne('/api/auth/login')
            .flush({ code: 'INVALID_CREDENTIALS'}, { status: 401, statusText: 'Unauthorized'});

        expect(error?.status).toBe(401);
        expect(service.accessToken()).toBeNull();
        expect(service.status()).toBe('anonymous');
    });

    it('login forgets the token when the profile cannot be loaded', () => {
    service.login({ email: USER.email, password: 'secret' }).subscribe({ error: () => undefined });
    http.expectOne('/api/auth/login').flush(TOKEN_RESPONSE);
    http.expectOne('/api/users/me').flush({}, { status: 500, statusText: 'Server Error' });

    expect(service.accessToken()).toBeNull();
    expect(service.currentUser()).toBeNull();
    expect(service.status()).toBe('anonymous');
  });

  it('register returns the created user without opening a session', () => {
    let created: User | undefined;
    const request = { email: USER.email, password: 'secret-123', firstName: 'Alice', lastName: 'Martin' };
    service.register(request).subscribe((user) => (created = user));

    const call = http.expectOne('/api/auth/register');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual(request);
    call.flush(USER, { status: 201, statusText: 'Created' });

    expect(created).toEqual(USER);
    expect(service.status()).toBe('unknown');
    expect(service.accessToken()).toBeNull();
  });

  it('refresh stores the new access token', () => {
    let result: string | undefined;
    service.refresh().subscribe((token) => (result = token));

    const call = http.expectOne('/api/auth/refresh');
    expect(call.request.method).toBe('POST');
    call.flush({ ...TOKEN_RESPONSE, accessToken: 'token-2' });

    expect(result).toBe('token-2');
    expect(service.accessToken()).toBe('token-2');
  });

  it('refresh clears the session on a 401', () => {
    logIn();

    service.refresh().subscribe({ error: () => undefined });
    http.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(service.accessToken()).toBeNull();
    expect(service.status()).toBe('anonymous');
  });

  it('refresh keeps the session when the network fails', () => {
    logIn();

    service.refresh().subscribe({ error: () => undefined });
    http.expectOne('/api/auth/refresh').error(new ProgressEvent('error'));

    // Une panne réseau ne prouve pas que la session est morte
    expect(service.accessToken()).toBe('token-1');
    expect(service.status()).toBe('authenticated');
  });

  it('restoreSession reconnects the user when the refresh cookie is still valid', () => {
    let restored: boolean | undefined;
    service.restoreSession().subscribe((value) => (restored = value));

    http.expectOne('/api/auth/refresh').flush(TOKEN_RESPONSE);
    http.expectOne('/api/users/me').flush(USER);

    expect(restored).toBe(true);
    expect(service.status()).toBe('authenticated');
    expect(service.currentUser()).toEqual(USER);
  });

  it('restoreSession resolves to false (never errors) for an anonymous visitor', () => {
    let restored: boolean | undefined;
    service.restoreSession().subscribe((value) => (restored = value));

    http.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(restored).toBe(false);
    expect(service.status()).toBe('anonymous');
  });

  it('logout clears the session', () => {
    logIn();

    service.logout().subscribe();
    const call = http.expectOne('/api/auth/logout');
    expect(call.request.method).toBe('POST');
    call.flush(null, { status: 204, statusText: 'No Content' });

    expect(service.accessToken()).toBeNull();
    expect(service.currentUser()).toBeNull();
    expect(service.status()).toBe('anonymous');
  });

  it('logout clears the session even when the server is unreachable', () => {
    logIn();

    service.logout().subscribe();
    http.expectOne('/api/auth/logout').error(new ProgressEvent('error'));

    expect(service.status()).toBe('anonymous');
    expect(service.accessToken()).toBeNull();
  });

    describe('refresh coordination', () => {
    afterEach(() => {
      // Retire le faux navigator.locks que le dernier test a pu installer
      Reflect.deleteProperty(navigator, 'locks');
    });

    it('shares a single HTTP call between concurrent refresh() calls', () => {
      const results: string[] = [];
      service.refresh().subscribe((token) => results.push(token));
      service.refresh().subscribe((token) => results.push(token));

      // expectOne échoue s'il y a deux requêtes : c'est tout le test
      http.expectOne('/api/auth/refresh').flush({ ...TOKEN_RESPONSE, accessToken: 'shared' });

      expect(results).toEqual(['shared', 'shared']);
    });

    it('starts a brand new HTTP call once the previous refresh is over', () => {
      service.refresh().subscribe();
      http.expectOne('/api/auth/refresh').flush(TOKEN_RESPONSE);

      service.refresh().subscribe();
      http.expectOne('/api/auth/refresh').flush({ ...TOKEN_RESPONSE, accessToken: 'token-2' });

      expect(service.accessToken()).toBe('token-2');
    });

    it('shares a failure with every waiting caller, then recovers on the next call', () => {
      const statuses: number[] = [];
      const onError = (error: HttpErrorResponse) => statuses.push(error.status);
      service.refresh().subscribe({ error: onError });
      service.refresh().subscribe({ error: onError });

      http.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });
      expect(statuses).toEqual([401, 401]);

      // L'échec ne reste pas collé : l'appel suivant repart de zéro
      service.refresh().subscribe();
      http.expectOne('/api/auth/refresh').flush(TOKEN_RESPONSE);
      expect(service.accessToken()).toBe('token-1');
    });

    it('wraps the refresh in a cross-tab Web Lock when available', async () => {
      // Faux gestionnaire de verrous : exécute le callback tout de suite, comme un verrou libre
      const request = vi.fn((_name: string, callback: () => Promise<string>) => callback());
      Object.defineProperty(navigator, 'locks', { value: { request }, configurable: true });

      const pending = firstValueFrom(service.refresh());
      http.expectOne('/api/auth/refresh').flush(TOKEN_RESPONSE);

      expect(await pending).toBe('token-1');
      expect(request).toHaveBeenCalledWith('teamflow-token-refresh', expect.any(Function));
    });
  });

    describe('session expiry', () => {
    const refused = { status: 401, statusText: 'Unauthorized' };

    it('flags the expiry when a refresh is refused while a session is open', () => {
      logIn();
      expect(service.sessionExpired()).toBe(false);

      service.refresh().subscribe({ error: () => undefined });
      http.expectOne('/api/auth/refresh').flush({}, refused);

      expect(service.sessionExpired()).toBe(true);
    });

    it('does not flag it for an anonymous visitor at startup', () => {
      service.restoreSession().subscribe();
      http.expectOne('/api/auth/refresh').flush({}, refused);

      expect(service.sessionExpired()).toBe(false);
    });

    it('does not flag it on a voluntary logout', () => {
      logIn();

      service.logout().subscribe();
      http.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });

      expect(service.sessionExpired()).toBe(false);
    });

    it('is reset by the next successful login', () => {
      logIn();
      service.refresh().subscribe({ error: () => undefined });
      http.expectOne('/api/auth/refresh').flush({}, refused);
      expect(service.sessionExpired()).toBe(true);

      logIn();

      expect(service.sessionExpired()).toBe(false);
    });
  });
});