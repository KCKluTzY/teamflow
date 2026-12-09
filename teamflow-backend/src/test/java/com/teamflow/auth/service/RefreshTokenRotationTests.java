package com.teamflow.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.teamflow.auth.exception.InvalidRefreshTokenException;
import com.teamflow.user.entity.User;
import com.teamflow.user.repository.UserRepository;


 //Rotation, réutilisation et concurrence des refresh tokens, contre un vrai PostgreSQL.

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RefreshTokenRotationTests {

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanDatabase() {
        // Ici l'ordre est important : d'abord refresh_token (clé étrangère vers app_user), ensuite app_user.
        // Sans ce ménage, les lignes validées polluent les autres classes de tests
        // (ex. AuthControllerTests compte les lignes de refresh_token).
        jdbc.update("DELETE FROM refresh_token");
        jdbc.update("DELETE FROM app_user");
    }


    private User newUser() {
        return users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "x".repeat(60), "Alice", "Martin"));
    }

    private UUID familyOf(String tokenValue) {
        return jdbc.queryForObject("SELECT family_id FROM refresh_token WHERE token_hash = ?", UUID.class,
                RefreshTokenService.hash(tokenValue));
    }

    private boolean isRevoked(String tokenValue) {
        return jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM refresh_token WHERE token_hash = ?",
                Boolean.class, RefreshTokenService.hash(tokenValue));
    }

    private int activeTokensIn(UUID familyId) {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE family_id = ? AND revoked_at IS NULL",
                Integer.class, familyId);
    }

    private int totalTokensIn(UUID familyId) {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE family_id = ?", Integer.class, familyId);
    }



    @Test
    void rotationIssuesANewTokenInTheSameFamilyAndRevokesTheOldOne() {
        User user = newUser();
        String first = service.startNewFamily(user).value();

        RefreshTokenService.RotationResult result = service.rotate(first);

        String second = result.refreshToken().value();
        assertThat(result.userId()).isEqualTo(user.getId());
        assertThat(second).isNotEqualTo(first);
        assertThat(familyOf(second)).isEqualTo(familyOf(first));   
        assertThat(isRevoked(first)).isTrue();                     
        assertThat(isRevoked(second)).isFalse();                   
    }

    @Test
    void rotationCanBeChainedManyTimes() {
        String token = service.startNewFamily(newUser()).value();
        UUID family = familyOf(token);

        for (int i = 0; i < 5; i++) {
            token = service.rotate(token).refreshToken().value();
        }
        assertThat(activeTokensIn(family)).isEqualTo(1);
        assertThat(totalTokensIn(family)).isEqualTo(6);
    }

    @Test
    void rotationExtendsTheExpiryFromNow() {
        String first = service.startNewFamily(newUser()).value();

        RefreshTokenService.IssuedRefreshToken second = service.rotate(first).refreshToken();

        // La durée de vie repart de zéro à chaque rotation (7 jours) : on vérifie > 6 jours
        // plutôt que == 7 jours, pour ne pas dépendre de l'heure exacte du test
        Boolean expiresInTheFuture = jdbc.queryForObject(
                "SELECT expires_at > now() + interval '6 days' FROM refresh_token WHERE token_hash = ?",
                Boolean.class, RefreshTokenService.hash(second.value()));
        assertThat(expiresInTheFuture).isTrue();
    }

    @Test
    void anUnknownTokenIsRejected() {
        assertThatThrownBy(() -> service.rotate("this-token-does-not-exist"))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void aNullOrBlankTokenIsRejected() {
        assertThatThrownBy(() -> service.rotate(null)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThatThrownBy(() -> service.rotate("   ")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void anExpiredTokenIsRejectedButIsNotTreatedAsReuse() {
        String token = service.startNewFamily(newUser()).value();
        // On "vieillit" le token directement en base. created_at doit rester antérieur à
        // expires_at, sinon la contrainte CHECK du schéma refuse la mise à jour.
        jdbc.update("UPDATE refresh_token SET created_at = now() - interval '2 days', "
                + "expires_at = now() - interval '1 day'");

        assertThatThrownBy(() -> service.rotate(token)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThat(isRevoked(token)).isFalse();
        assertThat(totalTokensIn(familyOf(token))).isEqualTo(1);
    }

    @Test
    void aTokenOfADisabledAccountIsRejected() {
        User user = newUser();
        String token = service.startNewFamily(user).value();
        jdbc.update("UPDATE app_user SET enabled = false WHERE id = ?", user.getId());

        assertThatThrownBy(() -> service.rotate(token)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThat(totalTokensIn(familyOf(token))).isEqualTo(1);
    }


    @Test
    void reusingARevokedTokenRevokesTheWholeFamily() {
        String first = service.startNewFamily(newUser()).value();
        String second = service.rotate(first).refreshToken().value();
        UUID family = familyOf(first);
        assertThat(activeTokensIn(family)).isEqualTo(1);
        assertThatThrownBy(() -> service.rotate(first)).isInstanceOf(InvalidRefreshTokenException.class);
        assertThat(isRevoked(second)).isTrue();
        assertThat(activeTokensIn(family)).isZero();
        assertThatThrownBy(() -> service.rotate(second)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void reuseDoesNotAffectOtherFamiliesOfTheSameUser() {
        User user = newUser();
        String phone = service.startNewFamily(user).value();
        String laptop = service.startNewFamily(user).value();
        service.rotate(phone);

        assertThatThrownBy(() -> service.rotate(phone)).isInstanceOf(InvalidRefreshTokenException.class);

        assertThat(isRevoked(laptop)).isFalse();
        assertThat(service.rotate(laptop).refreshToken().value()).isNotBlank();
    }


    @Test
    void revokeFamilyOfRevokesEveryActiveTokenOfTheFamily() {
        String first = service.startNewFamily(newUser()).value();
        String second = service.rotate(first).refreshToken().value();
        UUID family = familyOf(second);

        service.revokeFamilyOf(second);

        assertThat(activeTokensIn(family)).isZero();
        assertThatThrownBy(() -> service.rotate(second)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void revokeFamilyOfLeavesOtherFamiliesAlone() {
        User user = newUser();
        String phone = service.startNewFamily(user).value();
        String laptop = service.startNewFamily(user).value();

        service.revokeFamilyOf(phone);

        assertThat(isRevoked(phone)).isTrue();
        assertThat(isRevoked(laptop)).isFalse();
    }

    @Test
    void revokeFamilyOfNeverFailsOnUnknownOrMissingTokens() {
        // Se déconnecter doit toujours réussir, même avec un cookie périmé ou absent
        assertThatCode(() -> service.revokeFamilyOf("unknown")).doesNotThrowAnyException();
        assertThatCode(() -> service.revokeFamilyOf(null)).doesNotThrowAnyException();
        assertThatCode(() -> service.revokeFamilyOf("")).doesNotThrowAnyException();
    }

    @Test
    void concurrentRotationsOfTheSameTokenHaveExactlyOneWinner() throws Exception {
        String token = service.startNewFamily(newUser()).value();
        UUID family = familyOf(token);

        int callers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(callers);

        // Deux "loquets" pour que les 8 threads partent exactement ensemble :
        //  - ready : chaque thread signale "je suis prêt" puis attend ;
        //  - go    : le test l'ouvre quand tout le monde est prêt, c'est le coup de pistolet.
        // Sans ça, le premier thread finirait avant que le dernier démarre : pas de vraie collision.
        CountDownLatch ready = new CountDownLatch(callers);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> outcomes = new ArrayList<>();

        int winners = 0;
        try {
            for (int i = 0; i < callers; i++) {
                outcomes.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        service.rotate(token);
                        return true;      
                    } catch (InvalidRefreshTokenException e) {
                        return false;     
                    }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();   // tous prêts ?
            go.countDown();                                            // partez !

            for (Future<Boolean> outcome : outcomes) {
                // get(timeout) : si un thread reste bloqué (interblocage), le test échoue au lieu de se figer
                if (outcome.get(30, TimeUnit.SECONDS)) {
                    winners++;
                }
            }
        } finally {
            pool.shutdownNow();   // libère les threads même si une assertion échoue
        }

        assertThat(winners).isEqualTo(1);
        assertThat(totalTokensIn(family)).isEqualTo(2);
        assertThat(activeTokensIn(family)).isZero();
    }
}