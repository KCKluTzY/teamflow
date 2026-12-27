import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroupDirective, NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { finalize } from 'rxjs';

import { apiProblemOf, isServerUnavailable } from '../../../core/auth/api-error';
import { notBlank } from '../../auth/auth-validators';
import { Organization } from '../organization.models';
import { OrganizationService } from '../organization.service';

@Component({
  selector: 'app-organization-list',
  imports: [ReactiveFormsModule],
  templateUrl: './organization-list.html',
  styleUrl: './organization-list.scss',
})
export class OrganizationList {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(OrganizationService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly organizations = signal<Organization[] | null>(null);
  protected readonly loadError = signal<string | null>(null);
  protected readonly createError = signal<string | null>(null);
  protected readonly submitting = signal(false);

  protected readonly roleLabels = { OWNER: 'Propriétaire', ADMIN: 'Administrateur', MEMBER: 'Membre' };

  protected readonly form = this.fb.group({
    name: ['', [notBlank]],
    description: [''],
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loadError.set(null);
    this.service
      .listMine()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (organizations) => this.organizations.set(organizations),
        error: (error: unknown) => this.loadError.set(this.messageFor(error)),
      });
  }

  protected submit(formDirective: FormGroupDirective): void {
    if (this.submitting()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.createError.set(null);

    const raw = this.form.getRawValue();
    this.service
      .create({ name: raw.name.trim(), description: raw.description.trim() || null })
      .pipe(
        finalize(() => this.submitting.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          formDirective.resetForm(); 
          this.load(); 
        },
        error: (error: unknown) => this.handleCreateError(error),
      });
  }

  private handleCreateError(error: unknown): void {
    const problem = apiProblemOf(error);
    if (problem?.code === 'VALIDATION_FAILED' && problem.errors) {
      for (const [field, message] of Object.entries(problem.errors)) {
        const control = this.form.get(field);
        control?.setErrors({ server: message });
        control?.markAsTouched();
      }
      this.createError.set('Certains champs sont invalides.');
      return;
    }
    this.createError.set(this.messageFor(error));
  }

  private messageFor(error: unknown): string {
    return isServerUnavailable(error)
      ? 'Serveur indisponible. Réessayez dans un instant.'
      : 'Une erreur est survenue. Réessayez.';
  }
}