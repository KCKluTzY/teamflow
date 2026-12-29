export type OrganizationRole = 'OWNER' | 'ADMIN' | 'MEMBER';

export interface Organization {
    id: string;
    name: string;
    description: string | null;
    myRole: OrganizationRole;
    createdAt: string;
}

export interface CreateOrganizationRequest {
    name: string;
    description: string | null;
}

export const ROLE_LABELS: Record<OrganizationRole, string> = {
    OWNER: 'Propriétaire',
    ADMIN: 'Administrateur',
    MEMBER: 'Membre',
};

export interface Member {
    userId: string;
    email: string;
    firstName: string;
    lastName: string;
    role: OrganizationRole;
    joinedAt: string;
}

export interface AddMemberRequest {
    email: string;
    role: OrganizationRole;
}