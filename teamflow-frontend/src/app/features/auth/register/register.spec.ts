import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { LoginRequest, RegisterRequest, User } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { Register } from './register';

const USER: User = { id: 'u1', email: 'alice@example.com', firstName: 'Alice', lastName: 'Martin' };

function fill(root: HTMLElement, name: string, value: string): void {
  const input = root.querySelector<HTMLInputElement>(`input[formControlName="${name}"]`)!;
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

async function submit(fixture: ComponentFixture<Register>): Promise<void> {
  fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
  fixture.detectChanges();
  await fixture.whenStable();
}

/** Remplit un formulaire valide ; chaque test peut ensuite écraser un champ. */
function fillValidForm(root: HTMLElement): void {
  fill(root, 'firstName', 'Alice');
  fill(root, 'lastName', 'Martin');
  fill(root, 'email', 'alice@example.com');
  fill(root, 'password', 'secret-123');
  fill(root, 'confirmPassword', 'secret-123');
}

function setup(
  options: {
    register?: (request: RegisterRequest) => Observable<User>;
    login?: (credentials: LoginRequest) => Observable<User>;
  } = {},
) {
  const register = vi.fn(options.register ?? ((_request: RegisterRequest): Observable<User> => of(USER)));
  const login = vi.fn(options.login ?? ((_credentials: LoginRequest): Observable<User> => of(USER)));
  TestBed.configureTestingModule({
    imports: [Register],
    providers: [provideRouter([]), { provide: AuthService, useValue: { register, login } }],
  });

  const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  const fixture = TestBed.createComponent(Register);
  fixture.detectChanges();
  return { fixture, register, login, navigate, root: fixture.nativeElement as HTMLElement };
}

describe('Register', () => {
  it('does not call the API and shows the errors when the form is empty', async () => {
    const { fixture, register, root } = setup();

    await submit(fixture);

    expect(register).not.toHaveBeenCalled();
    expect(root.textContent).toContain('Le prénom est obligatoire');
    expect(root.textContent).toContain("L'e-mail est obligatoire");
    expect(root.textContent).toContain('Le mot de passe est obligatoire');
  });

  it('rejects a password that is too short', async () => {
    const { fixture, register, root } = setup();
    fillValidForm(root);
    fill(root, 'password', 'abc');
    fill(root, 'confirmPassword', 'abc');

    await submit(fixture);

    expect(register).not.toHaveBeenCalled();
    expect(root.textContent).toContain('au moins 8 caractères');
  });

  it('rejects a confirmation that does not match', async () => {
    const { fixture, register, root } = setup();
    fillValidForm(root);
    fill(root, 'confirmPassword', 'secret-124');

    await submit(fixture);

    expect(register).not.toHaveBeenCalled();
    expect(root.textContent).toContain('Les mots de passe ne correspondent pas');
  });

  it('creates the account, logs in and goes to the dashboard', async () => {
    const { fixture, register, login, navigate, root } = setup();
    fillValidForm(root);

    await submit(fixture);

    expect(register).toHaveBeenCalledWith({
      firstName: 'Alice',
      lastName: 'Martin',
      email: 'alice@example.com',
      password: 'secret-123',
    });
    expect(login).toHaveBeenCalledWith({ email: 'alice@example.com', password: 'secret-123' });
    expect(navigate).toHaveBeenCalledWith('/dashboard');
  });

  it('shows the error under the e-mail field when the address is already used', async () => {
    const conflict = new HttpErrorResponse({ status: 409, error: { code: 'EMAIL_ALREADY_USED' } });
    const { fixture, login, navigate, root } = setup({ register: () => throwError(() => conflict) });
    fillValidForm(root);

    await submit(fixture);

    expect(root.textContent).toContain('Cette adresse e-mail est déjà utilisée');
    expect(login).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('sends the user to the login page when the account is created but the login fails', async () => {
    const failure = new HttpErrorResponse({ status: 500 });
    const { fixture, navigate, root } = setup({ login: () => throwError(() => failure) });
    fillValidForm(root);

    await submit(fixture);

    expect(navigate).toHaveBeenCalledWith('/login');
    expect(navigate).not.toHaveBeenCalledWith('/dashboard');
  });

    it('shows the messages of the server under the fields it rejected', async () => {
    const rejected = new HttpErrorResponse({
      status: 400,
      error: { code: 'VALIDATION_FAILED', errors: { lastName: 'Nom refusé par le serveur' } },
    });
    const { fixture, login, root } = setup({ register: () => throwError(() => rejected) });
    fillValidForm(root);

    await submit(fixture);

    expect(root.textContent).toContain('Nom refusé par le serveur');
    expect(root.textContent).toContain('Certains champs sont invalides');
    expect(login).not.toHaveBeenCalled();
  });

  it('tells the user when the server is unavailable', async () => {
    const down = new HttpErrorResponse({ status: 503 });
    const { fixture, root } = setup({ register: () => throwError(() => down) });
    fillValidForm(root);

    await submit(fixture);

    expect(root.textContent).toContain('Serveur indisponible');
  });
});