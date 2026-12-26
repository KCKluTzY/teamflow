package com.teamflow.organization.service;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamflow.organization.dto.AddMemberRequest;
import com.teamflow.organization.dto.ChangeMemberRoleRequest;
import com.teamflow.organization.dto.MemberResponse;
import com.teamflow.organization.dto.TransferOwnershipRequest;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.exception.AccountNotFoundException;
import com.teamflow.organization.exception.AlreadyMemberException;
import com.teamflow.organization.exception.InsufficientRoleException;
import com.teamflow.organization.exception.LastOwnerProtectedException;
import com.teamflow.organization.exception.MemberNotFoundException;
import com.teamflow.organization.exception.MemberRemovalBlockedException;
import com.teamflow.organization.exception.SelfOwnershipTransferException;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@Service
public class OrganizationMemberService {
    private final OrganizationMemberRepository members;
    private final UserRepository users;
    private final OrganizationAccess access;
    private final ObjectProvider<MemberRemovalBlocker> removalBlockers;
    private final Clock clock;

    public OrganizationMemberService(OrganizationMemberRepository members, UserRepository users,
            OrganizationAccess access, ObjectProvider<MemberRemovalBlocker> removalBlockers, Clock clock){
        this.members = members;
        this.users = users;
        this.access = access;
        this.removalBlockers = removalBlockers;
        this.clock = clock;
        }

        /** ORG_05 : tout membre voit la liste. Propriétaires d'abord, puis par nom. */
    @Transactional(readOnly = true)
    public List<MemberResponse> list(UUID organizationId, UUID actorId) {
        access.requireMember(organizationId, actorId);
        return members.findByOrganizationId(organizationId).stream()
                // L'ordre de l'enum va de MEMBER à OWNER : on l'inverse pour afficher OWNER en premier
                .sorted(Comparator.comparing((OrganizationMember m) -> m.getRole()).reversed()
                        .thenComparing(m -> m.getUser().getLastName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(m -> m.getUser().getFirstName(), String.CASE_INSENSITIVE_ORDER))
                .map(MemberResponse::from)
                .toList();
    }

    /** ORG_06 : ajout par e-mail exact (RG-ORG-03). */
    @Transactional
    public MemberResponse add(UUID organizationId, UUID actorId, AddMemberRequest request) {
        OrganizationMember actor = access.requireRoleLocked(organizationId, actorId, OrganizationRole.ADMIN);
        // RG-ORG-06 : un ADMIN peut ajouter un MEMBER, pas un ADMIN ni un OWNER
        if (!actor.getRole().canManage(request.role())) {
            throw new InsufficientRoleException();
        }

        User user = users.findByEmail(normalize(request.email()))
                .filter(User::isEnabled)
                .orElseThrow(AccountNotFoundException::new);
        if (members.existsByOrganizationIdAndUserId(organizationId, user.getId())) {
            throw new AlreadyMemberException();
        }

        OrganizationMember member = members.save(
                new OrganizationMember(actor.getOrganization(), user, request.role(), clock.instant()));
        return MemberResponse.from(member);
    }

    /** ORG_07 : changement de rôle. */
    @Transactional
    public MemberResponse changeRole(UUID organizationId, UUID actorId, UUID targetUserId,
            ChangeMemberRoleRequest request) {
        OrganizationMember actor = access.requireRoleLocked(organizationId, actorId, OrganizationRole.ADMIN);
        // Le membre visé est cherché DANS cette organisation : l'identifiant d'un utilisateur d'une
        // autre organisation donne MEMBER_NOT_FOUND, jamais ses données (anti-IDOR)
        OrganizationMember target = members.findByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(MemberNotFoundException::new);
        OrganizationRole newRole = request.role();

        // RG-ORG-06 : l'acteur doit pouvoir gérer le rôle actuel de la cible ET le nouveau rôle
        if (!actor.getRole().canManage(target.getRole()) || !actor.getRole().canManage(newRole)) {
            throw new InsufficientRoleException();
        }
        // RG-ORG-04 : rétrograder le dernier OWNER est refusé
        if (target.getRole() == OrganizationRole.OWNER && newRole != OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(organizationId, OrganizationRole.OWNER) <= 1) {
            throw new LastOwnerProtectedException();
        }

        target.changeRole(newRole);
        return MemberResponse.from(target);
    }

    /** ORG_08 : retrait. */
    @Transactional
    public void remove(UUID organizationId, UUID actorId, UUID targetUserId) {
        OrganizationMember actor = access.requireRoleLocked(organizationId, actorId, OrganizationRole.ADMIN);
        OrganizationMember target = members.findByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(MemberNotFoundException::new);

        if (!actor.getRole().canManage(target.getRole())) {
            throw new InsufficientRoleException();
        }
        if (target.getRole() == OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(organizationId, OrganizationRole.OWNER) <= 1) {
            throw new LastOwnerProtectedException();
        }
        // RG-ORG-07 : les modules qui confient des responsabilités (projets, à l'étape 4) peuvent bloquer
        ensureNoBlockers(organizationId, targetUserId);

        members.delete(target);
    }

    // Même normalisation que l'inscription : sinon "Bob@Example.com" ne retrouverait pas "bob@example.com"
    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public void leave(UUID organizationId, UUID actorId) {
        // Verrou : deux OWNER qui partent en même temps passent l'un après l'autre
        OrganizationMember actor = access.requireRoleLocked(organizationId, actorId, OrganizationRole.MEMBER);
        if (actor.getRole() == OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(organizationId, OrganizationRole.OWNER) <= 1) {
            throw new LastOwnerProtectedException();
        }
        ensureNoBlockers(organizationId, actorId);
        members.delete(actor);
    }

    @Transactional
    public void transferOwnership(UUID organizationId, UUID actorId, TransferOwnershipRequest request) {
        OrganizationMember actor = access.requireRoleLocked(organizationId, actorId, OrganizationRole.OWNER);
        // Indispensable : sinon on se rétrograde soi-même et il peut ne rester aucun OWNER
        if (actorId.equals(request.newOwnerId())) {
            throw new SelfOwnershipTransferException();
        }
        OrganizationMember target = members
                .findByOrganizationIdAndUserId(organizationId, request.newOwnerId())
                .orElseThrow(MemberNotFoundException::new);

        target.changeRole(OrganizationRole.OWNER);
        actor.changeRole(OrganizationRole.ADMIN);
    }

    // RG-ORG-07 : partagé par remove() et leave()
    private void ensureNoBlockers(UUID organizationId, UUID userId) {
        List<RemovalBlocker> blockers = removalBlockers.orderedStream()
                .flatMap(blocker -> blocker.findBlockers(organizationId, userId).stream())
                .toList();
        if (!blockers.isEmpty()) {
            throw new MemberRemovalBlockedException(blockers);
        }
    }
}
