package com.teamflow.organization.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.teamflow.TestcontainersConfiguration;
import com.teamflow.organization.dto.ChangeMemberRoleRequest;
import com.teamflow.organization.entity.Organization;
import com.teamflow.organization.entity.OrganizationMember;
import com.teamflow.organization.entity.OrganizationRole;
import com.teamflow.organization.exception.InsufficientRoleException;
import com.teamflow.organization.exception.LastOwnerProtectedException;
import com.teamflow.organization.repository.OrganizationMemberRepository;
import com.teamflow.organization.repository.OrganizationRepository;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrganizationConcurrencyTests {

    @Autowired
    private OrganizationMemberService memberService;

    @Autowired
    private UserRepository users;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationMemberRepository members;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM organization"); // supprime aussi les appartenances (ON DELETE CASCADE)
        jdbc.update("DELETE FROM refresh_token");
        jdbc.update("DELETE FROM app_user");
    }

    private User newUser(String email) {
        return users.saveAndFlush(new User(email, "x".repeat(60), "Alice", "Martin"));
    }

    /** Un OWNER qui rétrograde l'autre : true s'il réussit, false s'il est refusé. */
    private boolean demote(CountDownLatch ready, CountDownLatch go, UUID organizationId, User actor, User target)
            throws InterruptedException {
        ready.countDown();
        go.await();
        try {
            memberService.changeRole(organizationId, actor.getId(), target.getId(),
                    new ChangeMemberRoleRequest(OrganizationRole.ADMIN));
            return true;
        } catch (InsufficientRoleException | LastOwnerProtectedException refused) {
            return false;
        }
    }

    @Test
    void twoOwnersCannotDemoteEachOtherAtTheSameTime() throws Exception {
        User alice = newUser("alice@example.com");
        User bob = newUser("bob@example.com");
        Organization organization = organizations.saveAndFlush(new Organization("Acme", null));
        UUID id = organization.getId();
        Instant joined = Instant.parse("2026-12-21T10:00:00Z");
        members.saveAndFlush(new OrganizationMember(organization, alice, OrganizationRole.OWNER, joined));
        members.saveAndFlush(new OrganizationMember(organization, bob, OrganizationRole.OWNER, joined));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> outcomes = new ArrayList<>();
        int successes = 0;
        try {
            outcomes.add(pool.submit(() -> demote(ready, go, id, alice, bob)));
            outcomes.add(pool.submit(() -> demote(ready, go, id, bob, alice)));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown(); // départ simultané

            for (Future<Boolean> outcome : outcomes) {
                if (outcome.get(30, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
        } finally {
            pool.shutdownNow();
        }

        // Sans le verrou, les deux réussiraient et l'organisation n'aurait plus aucun OWNER
        assertThat(successes).isEqualTo(1);
        assertThat(members.countByOrganizationIdAndRole(id, OrganizationRole.OWNER)).isEqualTo(1);
    }
}