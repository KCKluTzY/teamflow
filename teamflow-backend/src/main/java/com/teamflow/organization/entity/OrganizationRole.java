package com.teamflow.organization.entity;

/**
 * Rôle d'un utilisateur DANS une organisation. Ce rôle n'a aucun effet en dehors d'elle :
 * être ADMIN de l'organisation A ne donne aucun droit sur l'organisation B.
 *
 * <p>L'ordre de déclaration compte : les niveaux croissent de MEMBER à OWNER, et
 * {@link #isAtLeast} s'appuie dessus. On stocke le NOM du rôle en base (voir @Enumerated sur
 * l'entité), jamais sa position : réordonner l'enum ne corromprait donc pas les données.
 */
public enum OrganizationRole {

    MEMBER(1),
    ADMIN(2),
    OWNER(3);

    private final int level;

    OrganizationRole(int level) {
        this.level = level;
    }

    /** Vrai si ce rôle a au moins les droits du rôle demandé (ADMIN.isAtLeast(MEMBER) est vrai). */
    public boolean isAtLeast(OrganizationRole required) {
        return level >= required.level;
    }

    public boolean canManage(OrganizationRole target){
        return switch (this) {
            case OWNER -> true;
            case ADMIN -> target == MEMBER;
            case MEMBER -> false;
        };
    }
}