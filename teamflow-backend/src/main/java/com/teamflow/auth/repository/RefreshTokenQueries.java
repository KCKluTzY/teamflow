package com.teamflow.auth.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/* Pourquoi pas JPA ? La rotation doit être ATOMIQUE : "vérifier que le token est
 * actif" ET "le révoquer" doivent se faire en UNE seule instruction. Avec JPA on
 * ferait un SELECT, puis un UPDATE plus tard : entre les deux, une deuxième requête
 * pourrait lire "actif" elle aussi, et les deux obtiendraient un nouveau token.
 * Un UPDATE ... RETURNING n'a pas cette fenêtre : PostgreSQL verrouille la ligne.
 */
@Repository
public class RefreshTokenQueries {

    public record RotatedToken(UUID id, UUID userId, UUID familyId) {
    }

    public record TokenState(UUID familyId, Instant expiresAt, Instant revokedAt) {

        public boolean isRevoked() {
            return revokedAt != null;
        }
    }

    private static final RowMapper<RotatedToken> ROTATED_MAPPER = (rs, rowNum) -> new RotatedToken(
            rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class),
            rs.getObject("family_id", UUID.class));

    private static final RowMapper<TokenState> STATE_MAPPER = (rs, rowNum) -> {
        Timestamp revokedAt = rs.getTimestamp("revoked_at");
        return new TokenState(
                rs.getObject("family_id", UUID.class),
                rs.getTimestamp("expires_at").toInstant(),
                revokedAt == null ? null : revokedAt.toInstant());
    };

    private final JdbcTemplate jdbc;

    public RefreshTokenQueries(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<RotatedToken> revokeIfActive(String tokenHash, Instant now) {
        Timestamp ts = Timestamp.from(now);

        List<RotatedToken> rows = jdbc.query("""
                UPDATE refresh_token AS rt
                   SET revoked_at = ?
                  FROM app_user AS u
                 WHERE rt.user_id = u.id
                   AND u.enabled
                   AND rt.token_hash = ?
                   AND rt.revoked_at IS NULL
                   AND rt.expires_at > ?
                RETURNING rt.id, rt.user_id, rt.family_id
                """, ROTATED_MAPPER, ts, tokenHash, ts);

        return rows.stream().findFirst();
    }

    public Optional<TokenState> findState(String tokenHash) {
        return jdbc.query(
                "SELECT family_id, expires_at, revoked_at FROM refresh_token WHERE token_hash = ?",
                STATE_MAPPER, tokenHash).stream().findFirst();
    }

    public int revokeFamily(UUID familyId, Instant now) {
        return jdbc.update(
                "UPDATE refresh_token SET revoked_at = ? WHERE family_id = ? AND revoked_at IS NULL",
                Timestamp.from(now), familyId);
    }

    public int revokeFamilyOfToken(String tokenHash, Instant now) {
        return jdbc.update("""
                UPDATE refresh_token
                   SET revoked_at = ?
                 WHERE revoked_at IS NULL
                   AND family_id = (SELECT family_id FROM refresh_token WHERE token_hash = ?)
                """, Timestamp.from(now), tokenHash);
    }
}