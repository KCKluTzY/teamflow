import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Organization } from '../organization.models';
import { OrganizationList } from './organization-list';
import { provideRouter } from '@angular/router';

const URL = '/api/organizations';
const ACME: Organization = {
  id: 'o1', name: 'Acme', description: null, myRole: 'OWNER', createdAt: '2026-12-27T10:00:00Z',
};

describe('OrganizationList', () => {
  let fixture: ComponentFixture<OrganizationList>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [OrganizationList],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OrganizationList); // le constructeur lance le GET
    element = fixture.nativeElement;
  });

  afterEach(() => http.verify()); // aucune requête inattendue

  function loadWith(organizations: Organization[]): void {
    http.expectOne({ method: 'GET', url: URL }).flush(organizations);
    fixture.detectChanges();
  }

  function submit(name: string, description = ''): void {
    const input = element.querySelector<HTMLInputElement>('#name')!;
    input.value = name;
    input.dispatchEvent(new Event('input'));
    const area = element.querySelector<HTMLTextAreaElement>('#description')!;
    area.value = description;
    area.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  it('lists my organizations with a readable role', () => {
    loadWith([ACME]);

    expect(element.textContent).toContain('Acme');
    expect(element.textContent).toContain('Propriétaire');
  });

  it('shows the empty state', () => {
    loadWith([]);

    expect(element.textContent).toContain('Aucune organisation pour le moment');
  });

  it('creates an organization then reloads the list', () => {
    loadWith([]);
    submit('  Acme  ', '   ');

    const post = http.expectOne({ method: 'POST', url: URL });
    expect(post.request.body).toEqual({ name: 'Acme', description: null });
    post.flush(ACME);
    loadWith([ACME]);

    expect(element.textContent).toContain('Propriétaire');
  });

  it('does not call the API when the name is blank', () => {
    loadWith([]);
    submit('   ');

    http.expectNone({ method: 'POST', url: URL });
    expect(element.textContent).toContain('Le nom est obligatoire.');
  });

  it('shows the server validation message under the field', () => {
    loadWith([]);
    submit('Acme');

    http.expectOne({ method: 'POST', url: URL }).flush(
      { code: 'VALIDATION_FAILED', errors: { name: 'Nom trop long' } },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(element.textContent).toContain('Nom trop long');
  });

  it('offers to retry when the server is unreachable', () => {
    http.expectOne(URL).error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(element.textContent).toContain('Serveur indisponible');

    element.querySelector<HTMLButtonElement>('button[type="button"]')!.click();
    loadWith([ACME]);

    expect(element.textContent).toContain('Acme');
  });
});