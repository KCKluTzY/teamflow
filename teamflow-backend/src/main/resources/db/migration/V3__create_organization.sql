CREATE TABLE organization (
    id              uuid         NOT NULL DEFAULT gen_random_uuid(),
    name            varchar(100) NOT NULL,
    description     varchar(1000),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT      pk_organization  PRIMARY KEY (id),
    CONSTRAINT      ck_organization_name_not_blank CHECK (length(btrim(name)) > 0)
);

CREATE TABLE organization_member (
    id               uuid        NOT NULL DEFAULT gen_random_uuid(),
    organization_id  uuid        NOT NULL,
    user_id          uuid        NOT NULL,
    role             varchar(10) NOT NULL,
    joined_at        timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_organization_member PRIMARY KEY (id),
     -- RG-ORG-02 : une seule appartenance par couple (organisation, utilisateur).
    -- Cette contrainte sert aussi de cible aux clés étrangères composites des tables
    -- team_member et project_member (étapes suivantes) : "seul un membre de l'organisation
    -- peut rejoindre une équipe ou un projet" sera vrai par structure.
    CONSTRAINT uq_organization_member UNIQUE (organization_id, user_id),
    CONSTRAINT fk_organization_member_organization FOREIGN KEY (organization_id)
        REFERENCES organization (id) ON DELETE CASCADE,
    CONSTRAINT fk_organization_member_user FOREIGN KEY (user_id)
        REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_organization_member_role CHECK (role IN ('OWNER', 'ADMIN', 'MEMBER'))
);

CREATE INDEX idx_organization_member_user ON organization_member (user_id);