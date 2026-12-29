import { HttpClient } from "@angular/common/http";
import { Injectable, inject } from "@angular/core";
import { Observable } from "rxjs";

import { AddMemberRequest, CreateOrganizationRequest, Member, Organization, OrganizationRole} from "./organization.models";

const ORGANIZATIONS_URL = '/api/organizations';

@Injectable({ providedIn: 'root'})
export class OrganizationService {
    private readonly http = inject(HttpClient);

    listMine(): Observable<Organization[]> {
    return this.http.get<Organization[]>(ORGANIZATIONS_URL);
  }

  create(request: CreateOrganizationRequest): Observable<Organization> {
    return this.http.post<Organization>(ORGANIZATIONS_URL, request);
  }

  get(id: string): Observable<Organization> {
    return this.http.get<Organization>(`${ORGANIZATIONS_URL}/${id}`);
  }

  listMembers(id: string): Observable<Member[]> {
    return this.http.get<Member[]>(`${ORGANIZATIONS_URL}/${id}/members`);
  }

  addMember(id: string, request: AddMemberRequest): Observable<Member> {
    return this.http.post<Member>(`${ORGANIZATIONS_URL}/${id}/members`, request);
  }

    changeRole(id: string, userId: string, role: OrganizationRole): Observable<Member> {
    return this.http.patch<Member>(`${ORGANIZATIONS_URL}/${id}/members/${userId}`, { role });
  }

  removeMember(id: string, userId: string): Observable<void> {
    return this.http.delete<void>(`${ORGANIZATIONS_URL}/${id}/members/${userId}`);
  }

  leave(id: string): Observable<void> {
    return this.http.post<void>(`${ORGANIZATIONS_URL}/${id}/leave`, null);
  }

  transferOwnership(id: string, newOwnerId: string): Observable<void> {
    return this.http.post<void>(`${ORGANIZATIONS_URL}/${id}/transfer-ownership`, { newOwnerId });
  }
}
