import { WritableSignal, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';

import { App } from './app';
import { User } from './core/auth/auth.models';
import { AuthService } from './core/auth/auth.service';

describe('App', () => {
  let sessionExpired: WritableSignal<boolean>;

  beforeEach(async () => {
    sessionExpired = signal(false);
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        {
          // Faux AuthService : juste les membres que App et son Header lisent
          provide: AuthService,
          useValue: {
            currentUser: signal<User | null>(null).asReadonly(),
            sessionExpired: sessionExpired.asReadonly(),
            logout: () => of(undefined),
          },
        },
      ],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the brand in the header', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.brand')?.textContent).toContain('TeamFlow');
  });

  it('sends the user back to the login page when the session expires', async () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    expect(navigate).not.toHaveBeenCalled();

    sessionExpired.set(true);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: router.url } });
  });
});