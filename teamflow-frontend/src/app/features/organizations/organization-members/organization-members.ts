import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroupDirective, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, finalize, forkJoin } from 'rxjs';

import { apiProblemOf, isServerUnavailable } from '../../../core/auth/api-error';
import { AuthService } from '../../../core/auth/auth.service';
import { notBlank } from '../../auth/auth-validators';
import { Member, Organization, OrganizationRole, ROLE_LABELS } from '../organization.models';
import { OrganizationService } from '../organization.service';
import { RoleBadge } from '../role-badge/role-badge';

@Component({
  selector: 'app-organization-members',
  imports: [ReactiveFormsModule, RouterLink, RoleBadge, MatSelectModule, MatMenuModule],
  templateUrl: './organization-members.html',
  // on réutilise les cartes, champs et boutons de la page liste
  styleUrls: ['../organization-list/organization-list.scss', './organization-members.scss'],
})
export class OrganizationMembers {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(OrganizationService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly organizationId = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly organization = signal<Organization | null>(null);
  protected readonly members = signal<Member[]>([]);
  protected readonly loadError = signal<string | null>(null);
  protected readonly addError = signal<string | null>(null);
  protected readonly actionError = signal<string | null>(null);
  protected readonly submitting = signal(false);
  protected readonly busy = signal(false);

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

  protected isSelf(member: Member): boolean {
    return member.userId === this.auth.currentUser()?.id;
  }

  protected rolesFor(member: Member): OrganizationRole[] {
    if (this.organization()?.myRole !== 'OWNER' || this.isSelf(member)) {
      return [];
    }
    const all: OrganizationRole[] = ['OWNER', 'ADMIN', 'MEMBER'];
    return all.filter((role) => role !== member.role);
  }

  protected canRemove(member: Member): boolean {
    const myRole = this.organization()?.myRole;
    return !this.isSelf(member) && (myRole === 'OWNER' || (myRole === 'ADMIN' && member.role === 'MEMBER'));
  }

  protected changeRole(member: Member, role: OrganizationRole): void {
    this.run(this.service.changeRole(this.organizationId, member.userId, role), () => this.load());
  }

  protected remove(member: Member): void {
    if (confirm(`Retirer ${member.firstName} ${member.lastName} de ${this.organization()?.name} ?`)) {
      this.run(this.service.removeMember(this.organizationId, member.userId), () => this.load());
    }
  }

  protected transfer(member: Member): void {
    if (confirm(`Transférer la propriété de ${this.organization()?.name} à ${member.firstName} ${member.lastName} ? Vous deviendrez administrateur.`)) {
      this.run(this.service.transferOwnership(this.organizationId, member.userId), () => this.load());
    }
  }

  protected leave(): void {
    if (confirm(`Vous êtes sur le point de quitter ${this.organization()?.name} ?`)) {
      this.run(this.service.leave(this.organizationId), () => void this.router.navigateByUrl('/organizations'));
    }
  }

  private run(request: Observable<unknown>, onSuccess: () => void): void {
    this.busy.set(true);
    this.actionError.set(null);
    request
      .pipe(finalize(() => this.busy.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => onSuccess(),
        error: (error: unknown) => this.actionError.set(this.messageFor(error)),
      });
  }

  private messageFor(error: unknown): string {
    switch (apiProblemOf(error)?.code) {
      case 'USER_NOT_FOUND': return "Aucun compte n'utilise cet e-mail.";
      case 'ALREADY_MEMBER': return 'Cette personne est déjà membre.';
      case 'INSUFFICIENT_ROLE': return "Vous n'avez pas les droits nécessaires.";
      case 'ORGANIZATION_NOT_FOUND': return 'Organisation introuvable.';
      case 'LAST_OWNER_PROTECTED': return "L'organisation doit garder au moins un propriétaire.";
      case 'MEMBER_REMOVAL_BLOCKED': return 'Ce membre a encore des responsabilités en cours.';
      case 'MEMBER_NOT_FOUND': return "Cette personne n'est plus membre.";
    }
    return isServerUnavailable(error)
      ? 'Serveur indisponible. Réessayez dans un instant.'
      : 'Une erreur est survenue. Réessayez.';
  }
}