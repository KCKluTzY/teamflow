import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';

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
})