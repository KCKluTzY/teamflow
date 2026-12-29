import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroupDirective, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, forkJoin } from 'rxjs';

import { apiProblemOf, isServerUnavailable } from '../../../core/auth/api-error';
import { notBlank } from '../../auth/auth-validators';
import { Member, Organization, OrganizationRole, ROLE_LABELS } from '../organization.models';
import { OrganizationService } from '../organization.service';
import { RoleBadge } from '../role-badge/role-badge';
import { MatSelectModule } from '@angular/material/select';

@Component({
  selector: 'app-organization-members',
  imports: [ReactiveFormsModule, RouterLink, RoleBadge, MatSelectModule],
  templateUrl: './organization-members.html',
  // on réutilise les cartes, champs et boutons de la page liste
  styleUrls: ['../organization-list/organization-list.scss', './organization-members.scss'],
})
export class OrganizationMembers {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(OrganizationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly organizationId = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly organization = signal<Organization | null>(null);
  protected readonly members = signal<Member[]>([]);
  protected readonly loadError = signal<string | null>(null);
  protected readonly addError = signal<string | null>(null);
  protected readonly submitting = signal(false);

  // Confort d'affichage seulement : c'est le back qui autorise
  protected readonly assignableRoles = computed<OrganizationRole[]>(() => {
    switch (this.organization()?.myRole) {
      case 'OWNER': return ['MEMBER', 'ADMIN', 'OWNER'];
      case 'ADMIN': return ['MEMBER'];
      default: return [];
    }
  });

  protected readonly form = this.fb.group({
    email: ['', [notBlank, Validators.email, Validators.maxLength(255)]],
    role: this.fb.control<OrganizationRole>('MEMBER'),
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loadError.set(null);
    forkJoin({
      organization: this.service.get(this.organizationId),
      members: this.service.listMembers(this.organizationId),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ organization, members }) => {
          this.organization.set(organization);
          this.members.set(members);
        },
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
    this.addError.set(null);

    const { email, role } = this.form.getRawValue();
    this.service
      .addMember(this.organizationId, { email: email.trim(), role })
      .pipe(finalize(() => this.submitting.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          formDirective.resetForm();
          this.load(); // le serveur renvoie la liste triée
        },
        error: (error: unknown) => this.addError.set(this.messageFor(error)),
      });
  }

  private messageFor(error: unknown): string {
    switch (apiProblemOf(error)?.code) {
      case 'USER_NOT_FOUND': return "Aucun compte n'utilise cet e-mail.";
      case 'ALREADY_MEMBER': return 'Cette personne est déjà membre.';
      case 'INSUFFICIENT_ROLE': return "Vous n'avez pas les droits nécessaires.";
      case 'ORGANIZATION_NOT_FOUND': return 'Organisation introuvable.';
    }
    return isServerUnavailable(error)
      ? 'Serveur indisponible. Réessayez dans un instant.'
      : 'Une erreur est survenue. Réessayez.';
  }
}