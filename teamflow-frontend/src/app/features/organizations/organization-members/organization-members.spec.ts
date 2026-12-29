import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { Member, Organization, OrganizationRole } from '../organization.models';
import { OrganizationMembers } from './organization-members';

const URL = '/api/organizations/o1';
const ALICE: Member = {
  userId: 'u1', email: 'alice@example.com', firstName: 'Alice', lastName: 'Martin',
  role: 'OWNER', joinedAt: '2026-12-28T10:00:00Z',
};

function organization(myRole: OrganizationRole): Organization {
  return { id: 'o1', name: 'Acme', description: null, myRole, createdAt: '2026-12-28T10:00:00Z' };
}

describe('OrganizationMembers', () => {
  let fixture: ComponentFixture<OrganizationMembers>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [OrganizationMembers],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        // simule l'URL /organizations/o1/members
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: 'o1' }) } } },
      ],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OrganizationMembers);
    element = fixture.nativeElement;
  });

  afterEach(() => http.verify());

  function load(myRole: OrganizationRole = 'OWNER'): void {
    http.expectOne({ method: 'GET', url: URL }).flush(organization(myRole));
    http.expectOne({ method: 'GET', url: `${URL}/members` }).flush([ALICE]);
    fixture.detectChanges();
  }

  function submit(email: string): void {
    const input = element.querySelector<HTMLInputElement>('#email')!;
    input.value = email;
    input.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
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
    post.flush({ ...ALICE, userId: 'u2', role: 'MEMBER' });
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
});