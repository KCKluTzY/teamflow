import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, catchError, finalize, switchMap } from 'rxjs';

import { apiProblemOf, isServerUnavailable } from '../../../core/auth/api-error';
import { AuthService } from '../../../core/auth/auth.service';
import {
  PASSWORD_MAX_BYTES,
  PASSWORD_MIN_LENGTH,
  matchesSibling,
  notBlank,
  utf8MaxBytes,
} from '../auth-validators';

@Component({
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
  ],
  selector: 'app-register',
  styleUrl: './register.scss',
  templateUrl: './register.html',
})
export class Register {
    private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  
  protected readonly passwordMinLength = PASSWORD_MIN_LENGTH;
  protected readonly passwordMaxBytes = PASSWORD_MAX_BYTES;

  private readonly form = this.fb.group({
    firstName: ['', [notBlank, Validators.maxLength(100)]],
    lastName: ['', [notBlank, Validators.maxLength(100)]],
    email: ['', [notBlank, Validators.email, Validators.maxLength(255)]],
    password: ['', [notBlank, Validators.minLength(PASSWORD_MIN_LENGTH), utf8MaxBytes(PASSWORD_MAX_BYTES)]],
    confirmPassword: ['', [notBlank, matchesSibling('password')]],
  });

  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal<string | null>(null);

  constructor() {

    this.form.controls.password.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(()=> this.form.controls.confirmPassword.updateValueAndValidity());
  }

  protected submit(): void{
    if(this.submitting()){
      return;
    }
    if(this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set(null);

    const raw = this.form.getRawValue();
    const email = raw.email.trim();
    const { password } = raw; 

    this.auth
      .register({ firstName: raw.firstName.trim(), lastName: raw.lastName.trim(), email, password })
      .pipe(
        switchMap(() =>
        this.auth.login({email, password}).pipe(
          catchError(() => {
            void this.router.navigateByUrl('/login');
            return EMPTY;
          }),
        ),
      ),
        finalize(() => this.submitting.set(false))
      )
      .subscribe({
        next: () => void this.router.navigateByUrl('/dashboard'),
        error: (error: unknown) => this.handleError(error),
      });
  }

  private handleError(error: unknown): void {
    const problem = apiProblemOf(error);

    // E-mail déjà pris : l'erreur appartient au champ e-mail. setErrors la pose à la main ; elle
    // disparaît toute seule dès que l'utilisateur modifie l'e-mail (le champ se revalide).
    if (problem?.code === 'EMAIL_ALREADY_USED') {
      this.form.controls.email.setErrors({ emailTaken: true });
      this.form.controls.email.markAsTouched();
      return;
    }

    // Le serveur a refusé des champs que le client avait acceptés : on affiche son message sous chaque champ
    if (problem?.code === 'VALIDATION_FAILED' && problem.errors) {
      for (const [field, message] of Object.entries(problem.errors)) {
        const control = this.form.get(field);
        control?.setErrors({ server: message });
        control?.markAsTouched();
      }
      this.errorMessage.set('Certains champs sont invalides.');
      return;
    }

    this.errorMessage.set(
      isServerUnavailable(error)
        ? 'Serveur indisponible. Réessayez dans un instant.'
        : 'Une erreur est survenue. Réessayez.',
    );
  }
}
