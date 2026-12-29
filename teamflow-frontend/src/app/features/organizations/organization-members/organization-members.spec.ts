import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { vi } from 'vitest';

import { AuthService } from '../../../core/auth/auth.service';
import { Member, Organization, OrganizationRole } from '../organization.models';
import { OrganizationMembers } from './organization-members';

const URL = '/api/organizations/o1';
const ALICE: Member = {
  userId: 'u1', email: 'alice@example.com', firstName: 'Alice', lastName: 'Martin',
  role: 'OWNER', joinedAt: '2026-12-28T10:00:00Z',
};
const BOB: Member = { ...ALICE, userId: 'u2', email: 'bob@example.com', firstName: 'Bob', role: 'MEMBER' };
const NO_CONTENT = { status: 204, statusText: 'No Content' };

function organization(myRole: OrganizationRole): Organization {
  return { id: 'o1', name: 'Acme', description: null, myRole, createdAt: '2026-12-28T10:00:00Z' };
}

describe('OrganizationMembers', () => {
  let fixture: ComponentFixture<OrganizationMembers>;
  let http: HttpTestingController;
  let element: HTMLElement;
  const confirmMock = vi.fn(() => true);

  beforeEach(async () => {
    confirmMock.mockReset().mockReturnValue(true);
    vi.stubGlobal('confirm', confirmMock); // remplace la boîte de dialogue du navigateur

    await TestBed.configureTestingModule({
      imports: [OrganizationMembers],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: 'o1' }) } } },
        // on est connecté en tant qu'Alice (u1)
        { provide: AuthService, useValue: { currentUser: signal({ ...ALICE, id: 'u1' }).asReadonly() } },
      ],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OrganizationMembers);
    element = fixture.nativeElement;
  });

  afterEach(() => {
    http.verify();
    vi.unstubAllGlobals();
  });

  function load(myRole: OrganizationRole = 'OWNER', members: Member[] = [ALICE]): void {
    http.expectOne({ method: 'GET', url: URL }).flush(organization(myRole));
    http.expectOne({ method: 'GET', url: `${URL}/members` }).flush(members);
    fixture.detectChanges();
  }

  function submit(email: string): void {
    const input = element.querySelector<HTMLInputElement>('#email')!;
    input.value = email;
    input.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  // index 0 = Alice, 1 = Bob. Le menu est rendu dans document.body
  function openMenu(index: number): HTMLButtonElement[] {
    element.querySelectorAll<HTMLButtonElement>('button.more')[index].click();
    fixture.detectChanges();
    return Array.from(document.querySelectorAll<HTMLButtonElement>('button[mat-menu-item]'));
  }

  function choose(index: number, label: string): void {
    openMenu(index).find((item) => item.textContent?.includes(label))!.click();
    fixture.detectChanges();
  }

  it('lists the members with their role', () => {
    load();

    expect(element.textContent).toContain('Alice Martin');
    expect(element.textContent).toContain('Propriétaire');
    expect(element.textContent).toContain('1 membre');
  });

  it('hides the add form from a plain member', () => {
    load('MEMBER');

    expect(element.querySelector('form')).toBeNull();
  });

  it('adds a member then reloads the list', () => {
    load();
    submit('bob@example.com');

    const post = http.expectOne({ method: 'POST', url: `${URL}/members` });
    expect(post.request.body).toEqual({ email: 'bob@example.com', role: 'MEMBER' });
    post.flush(BOB);
    load();
  });

  it('does not call the API when the e-mail is invalid', () => {
    load();
    submit('pas-un-email');

    http.expectNone({ method: 'POST', url: `${URL}/members` });
    expect(element.textContent).toContain('Saisissez une adresse e-mail valide.');
  });

  it('explains why the member cannot be added', () => {
    load();
    submit('bob@example.com');

    http.expectOne({ method: 'POST', url: `${URL}/members` }).flush(
      { code: 'ALREADY_MEMBER' },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();

    expect(element.textContent).toContain('Cette personne est déjà membre.');
  });

  it('offers an owner every action on another member', () => {
    load('OWNER', [ALICE, BOB]);

    const labels = openMenu(1).map((item) => item.textContent!.trim());

    expect(labels).toEqual(['Passer Propriétaire', 'Passer Administrateur', 'Transférer la propriété', 'Retirer']);
  });

  it('only offers to leave on my own line', () => {
    load('OWNER', [ALICE, BOB]);

    const labels = openMenu(0).map((item) => item.textContent!.trim());

    expect(labels).toEqual(["Quitter l'organisation"]);
  });

  it('hides the actions on others from a plain member', () => {
    load('MEMBER', [ALICE, BOB]);

    const bobButton = element.querySelectorAll<HTMLButtonElement>('button.more')[1];

    expect(bobButton.style.visibility).toBe('hidden');
  });

  it('changes a role then reloads', () => {
    load('OWNER', [ALICE, BOB]);
    choose(1, 'Passer Administrateur');

    const patch = http.expectOne({ method: 'PATCH', url: `${URL}/members/u2` });
    expect(patch.request.body).toEqual({ role: 'ADMIN' });
    patch.flush({ ...BOB, role: 'ADMIN' });
    load('OWNER', [ALICE, BOB]);
  });

  it('removes a member after confirmation', () => {
    load('OWNER', [ALICE, BOB]);
    choose(1, 'Retirer');

    http.expectOne({ method: 'DELETE', url: `${URL}/members/u2` }).flush(null, NO_CONTENT);
    load();
  });

  it('does nothing when the confirmation is cancelled', () => {
    confirmMock.mockReturnValue(false);
    load('OWNER', [ALICE, BOB]);
    choose(1, 'Retirer');

    http.expectNone(`${URL}/members/u2`);
  });

  it('transfers the ownership', () => {
    load('OWNER', [ALICE, BOB]);
    choose(1, 'Transférer la propriété');

    const post = http.expectOne({ method: 'POST', url: `${URL}/transfer-ownership` });
    expect(post.request.body).toEqual({ newOwnerId: 'u2' });
    post.flush(null, NO_CONTENT);
    load('ADMIN', [ALICE, BOB]);
  });

  it('leaves then goes back to my organizations', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    load('OWNER', [ALICE, BOB]);
    choose(0, 'Quitter');

    http.expectOne({ method: 'POST', url: `${URL}/leave` }).flush(null, NO_CONTENT);

    expect(navigate).toHaveBeenCalledWith('/organizations');
  });

  it('explains why the last owner cannot leave', () => {
    load();
    choose(0, 'Quitter');

    http.expectOne({ method: 'POST', url: `${URL}/leave` }).flush(
      { code: 'LAST_OWNER_PROTECTED' },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();

    expect(element.textContent).toContain('au moins un propriétaire');
  });
});