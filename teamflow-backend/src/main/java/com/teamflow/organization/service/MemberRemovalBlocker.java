package com.teamflow.organization.service;

import java.util.List;
import java.util.UUID;

public interface MemberRemovalBlocker {
    List<RemovalBlocker> findBlockers(UUID organizationId, UUID userId);
}
