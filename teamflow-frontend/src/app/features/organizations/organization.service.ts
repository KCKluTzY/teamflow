import { HttpClient } from "@angular/common/http";
import { Injectable, inject } from "@angular/core";
import { Observable } from "rxjs";

import { CreateOrganizationRequest, Organization} from "./organization.models";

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
}