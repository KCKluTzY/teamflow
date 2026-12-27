export type OrgnanizationRole = 'OWNER' | 'ADMIN' | 'MEMBER';

export interface Organization {
    id: string;
    name: string;
    description: string | null;
    myRole: OrgnanizationRole;
    createdAt: string;
}

export interface CreateOrganizationRequest {
    name: string;
    description: string | null;
}  