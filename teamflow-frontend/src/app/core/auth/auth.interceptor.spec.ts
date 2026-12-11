import { HttpClient, provideHttpClient, withInterceptors, HttpErrorResponse } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';

const UNAUTHORIZED = { status: 401, statusText: 'Unauthorized' };
const tokenResponse = (accessToken: string) => ({ accessToken, tokenType: 'Bearer', expiresIn: 900 });

describe('authInterceptor', () => {
    let client: HttpClient;
    let http: HttpTestingController;
    let auth: AuthService;

    beforeEach(() => {
        TestBed.configureTestingModule({
            providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
        });
        client = TestBed.inject(HttpClient);
        http = TestBed.inject(HttpTestingController);
        auth= TestBed.inject(AuthService);
    });

    afterEach(() => http.verify());

    function holdToken(token: string): void{
        auth.refresh().subscribe();
        http
            .expectOne('/api/auth/refresh')
            .flush({ accessToken: token, tokenType: 'Bearer', expiresIn: 900});
    }

    it('adds the bearer token to API calls', () => {
    holdToken('abc');

    client.get('/api/projects').subscribe();

    expect(http.expectOne('/api/projects').request.headers.get('Authorization')).toBe('Bearer abc');
  });

  it('adds nothing when there is no token', () => {
    client.get('/api/projects').subscribe();

    expect(http.expectOne('/api/projects').request.headers.has('Authorization')).toBe(false);
  });

  it('never adds the token to /api/auth/* calls', () => {
    holdToken('abc');

    client.post('/api/auth/login', {}).subscribe();

    expect(http.expectOne('/api/auth/login').request.headers.has('Authorization')).toBe(false);
  });

  it('never sends the token to other servers or non-API URLs', () => {
    holdToken('abc');

    client.get('https://other.example/api/projects').subscribe();
    client.get('/actuator/health').subscribe();

    expect(http.expectOne('https://other.example/api/projects').request.headers.has('Authorization')).toBe(false);
    expect(http.expectOne('/actuator/health').request.headers.has('Authorization')).toBe(false);
  });

    describe('on a 401', () => {
    it('refreshes once then replays the request with the new token', () => {
      holdToken('old');
      let body: unknown;
      client.get('/api/projects').subscribe((response) => (body = response));

      http.expectOne('/api/projects').flush({}, UNAUTHORIZED);
      http.expectOne('/api/auth/refresh').flush(tokenResponse('new'));

      const replay = http.expectOne('/api/projects');
      expect(replay.request.headers.get('Authorization')).toBe('Bearer new');
      replay.flush({ ok: true });
      expect(body).toEqual({ ok: true });
    });

    it('triggers a single refresh for several simultaneous 401s', () => {
      holdToken('old');
      client.get('/api/a').subscribe();
      client.get('/api/b').subscribe();

      http.expectOne('/api/a').flush({}, UNAUTHORIZED);
      http.expectOne('/api/b').flush({}, UNAUTHORIZED);
      // expectOne échoue s'il y a deux refresh : un seul pour les deux requêtes
      http.expectOne('/api/auth/refresh').flush(tokenResponse('new'));

      const replayA = http.expectOne('/api/a');
      const replayB = http.expectOne('/api/b');
      expect(replayA.request.headers.get('Authorization')).toBe('Bearer new');
      expect(replayB.request.headers.get('Authorization')).toBe('Bearer new');
      replayA.flush({});
      replayB.flush({});
    });

    it('does not try to refresh when the request carried no token', () => {
      let status: number | undefined;
      client.get('/api/projects').subscribe({ error: (e: HttpErrorResponse) => (status = e.status) });

      http.expectOne('/api/projects').flush({}, UNAUTHORIZED);

      http.expectNone('/api/auth/refresh');
      expect(status).toBe(401);
    });

    it('retries only once: a second 401 is handed back to the caller', () => {
      holdToken('old');
      let status: number | undefined;
      client.get('/api/projects').subscribe({ error: (e: HttpErrorResponse) => (status = e.status) });

      http.expectOne('/api/projects').flush({}, UNAUTHORIZED);
      http.expectOne('/api/auth/refresh').flush(tokenResponse('new'));
      http.expectOne('/api/projects').flush({}, UNAUTHORIZED);

      expect(status).toBe(401);
      http.expectNone('/api/auth/refresh');
    });

    it('hands back the error and ends the session when the refresh itself fails', () => {
      holdToken('old');
      let status: number | undefined;
      client.get('/api/projects').subscribe({ error: (e: HttpErrorResponse) => (status = e.status) });

      http.expectOne('/api/projects').flush({}, UNAUTHORIZED);
      http.expectOne('/api/auth/refresh').flush({}, UNAUTHORIZED);

      expect(status).toBe(401);
      expect(auth.accessToken()).toBeNull();
      expect(auth.status()).toBe('anonymous');
      http.expectNone('/api/projects'); // pas de rejeu : on n'a pas de token valide à utiliser
    });

    it('replays with the current token, without refreshing, when another request already did', () => {
      holdToken('old');
      client.get('/api/projects').subscribe();
      const late = http.expectOne('/api/projects'); // partie avec 'old', réponse pas encore arrivée

      // Pendant ce temps, un autre appelant rafraîchit le token
      auth.refresh().subscribe();
      http.expectOne('/api/auth/refresh').flush(tokenResponse('new'));

      // Le 401 en retard arrive : le token courant ('new') diffère de celui envoyé ('old')
      late.flush({}, UNAUTHORIZED);

      http.expectNone('/api/auth/refresh');
      const replay = http.expectOne('/api/projects');
      expect(replay.request.headers.get('Authorization')).toBe('Bearer new');
      replay.flush({});
    });
  });
})