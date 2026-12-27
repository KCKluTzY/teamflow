import { WritableSignal, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';

import { User } from '../../auth/auth.models';
import { AuthService } from '../../auth/auth.service';
import { Header } from './header';

describe('Header', () => {
  let currentUser: WritableSignal<User | null>;
  const logout = vi.fn(() => of(undefined));

  beforeEach(async () => {
    currentUser = signal<User | null>(null);
    logout.mockClear();
    await TestBed.configureTestingModule({
      imports: [Header],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentUser: currentUser.asReadonly(), logout } },
      ],
    }).compileComponents();
  });

  // Le contenu du mat-menu est rendu dans document.body, pas dans le composant
  function openMenu(fixture: ComponentFixture<Header>): void {
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.account')!.click();
    fixture.detectChanges();
  }

  it('offers to log in or register to an anonymous visitor', () => {
    const fixture = TestBed.createComponent(Header);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent;
    expect(text).toContain('TeamFlow');
    expect(text).toContain('Connexion');
    expect(text).toContain('Inscription');
    expect(text).not.toContain('Organisations');
  });

  it('shows the user name and a logout button once authenticated', () => {
    currentUser.set({ id: 'u1', email: 'a@b.fr', firstName: 'Alice', lastName: 'Martin' });
    const fixture = TestBed.createComponent(Header);
    fixture.detectChanges();
    openMenu(fixture);

    const text = document.body.textContent;
    expect(text).toContain('Alice Martin');
    expect(text).toContain('Se déconnecter');
    expect(text).not.toContain('Inscription');
  });

  it('logs out then goes back to the login page', () => {
    currentUser.set({ id: 'u1', email: 'a@b.fr', firstName: 'Alice', lastName: 'Martin' });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Header);
    fixture.detectChanges();
    openMenu(fixture);

    Array.from(document.querySelectorAll<HTMLButtonElement>('button[mat-menu-item]'))
      .find((button) => button.textContent?.includes('Se déconnecter'))!
      .click();

    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/login');
  });
});