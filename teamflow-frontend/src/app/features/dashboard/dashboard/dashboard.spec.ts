import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { User } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { Dashboard } from './dashboard';

const USER: User = { id: 'u1', email: 'a@b.fr', firstName: 'Alice', lastName: 'Martin' };

describe('Dashboard', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentUser: signal<User | null>(USER).asReadonly() } },
      ],
    }).compileComponents();
  });

  it('greets the user by first name', () => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('h1')?.textContent).toContain('Bonjour Alice');
  });

  it('shows the API status card', () => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('app-api-status-card')).not.toBeNull();
  });
});