import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { Router, provideRouter } from '@angular/router';
import { Observable, Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { LoginRequest, User } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { Login } from './login';

const USER: User = { id: 'u1', email: 'alice@example.com', firstName: 'Alice', lastName: 'Martin' };

/** Écrit dans un champ comme le ferait l'utilisateur : valeur puis événement "input". */
function fill(root: HTMLElement, selector: string, value: string): void {
  const input = root.querySelector<HTMLInputElement>(selector)!;
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

/** Soumet le formulaire (événement "submit", celui que déclenche aussi la touche Entrée). */
async function submit(fixture: ComponentFixture<Login>): Promise<void> {
  fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
  fixture.detectChanges();
  await fixture.whenStable();
}

async function setup(
  options: {
    returnUrl?: string;
    sessionExpired?: boolean;
    login?: (credentials: LoginRequest) => Observable<User>;
  } = {},
) {
  const login = vi.fn(options.login ?? ((_credentials: LoginRequest): Observable<User> => of(USER)));
  TestBed.configureTestingModule({
    imports: [Login],
    providers: [
      provideRouter([]),
      {
        // Faux AuthService : le composant n'a besoin que de login() et sessionExpired
        provide: AuthService,
        useValue: { login, sessionExpired: signal(options.sessionExpired ?? false).asReadonly() },
      },
    ],
  });

  const router = TestBed.inject(Router);
  if (options.returnUrl) {
    // Vraie navigation : le composant lira returnUrl comme en production
    await router.navigate(['/'], { queryParams: { returnUrl: options.returnUrl } });
  }
  const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);

  const fixture = TestBed.createComponent(Login);
  fixture.detectChanges();
  return { fixture, login, navigate, root: fixture.nativeElement as HTMLElement };
}

describe('Login', () => {
  it('does not call the API and shows the errors when the form is empty', async () => {
    const { fixture, login, root } = await setup();

    await submit(fixture);

    expect(login).not.toHaveBeenCalled();
    expect(root.textContent).toContain("L'e-mail est obligatoire");
    expect(root.textContent).toContain('Le mot de passe est obligatoire');
  });

  it('logs in and goes to the dashboard by default', async () => {
    const { fixture, login, navigate, root } = await setup();
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);

    expect(login).toHaveBeenCalledWith({ email: 'alice@example.com', password: 'secret-123' });
    expect(navigate).toHaveBeenCalledWith('/dashboard');
  });

  it('goes back to the page the user came from', async () => {
    const { fixture, navigate, root } = await setup({ returnUrl: '/projects/1' });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);

    expect(navigate).toHaveBeenCalledWith('/projects/1');
  });

  it('ignores an unsafe returnUrl (open redirect)', async () => {
    const { fixture, navigate, root } = await setup({ returnUrl: '//evil.example' });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);

    expect(navigate).toHaveBeenCalledWith('/dashboard');
  });

  it('shows a clear message on wrong credentials and lets the user retry', async () => {
    const error = new HttpErrorResponse({ status: 401, error: { code: 'INVALID_CREDENTIALS' } });
    const { fixture, navigate, root } = await setup({ login: () => throwError(() => error) });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'wrong');

    await submit(fixture);

    expect(root.textContent).toContain('E-mail ou mot de passe incorrect.');
    expect(navigate).not.toHaveBeenCalled();
    expect(root.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(false);
  });

  it('tells the user when the server is unavailable', async () => {
    const error = new HttpErrorResponse({ status: 503 });
    const { fixture, root } = await setup({ login: () => throwError(() => error) });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);

    expect(root.textContent).toContain('Serveur indisponible');
  });

  it('tells the user when the session has expired', async () => {
    const { root } = await setup({ sessionExpired: true });

    expect(root.textContent).toContain('Votre session a expiré');
  });

  it('shows a generic message for an unexpected error', async () => {
    const error = new HttpErrorResponse({ status: 400, error: { code: 'SOMETHING_ELSE' } });
    const { fixture, root } = await setup({ login: () => throwError(() => error) });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);

    expect(root.textContent).toContain('Une erreur est survenue');
  });

  it('ignores a second submit while the first one is still running', async () => {
    // Un Subject qui n'émet jamais : la connexion reste "en cours"
    const pending = new Subject<User>();
    const { fixture, login, root } = await setup({ login: () => pending });
    fill(root, 'input[formControlName="email"]', 'alice@example.com');
    fill(root, 'input[formControlName="password"]', 'secret-123');

    await submit(fixture);
    await submit(fixture);

    expect(login).toHaveBeenCalledTimes(1);
    expect(root.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(true);
  });
});