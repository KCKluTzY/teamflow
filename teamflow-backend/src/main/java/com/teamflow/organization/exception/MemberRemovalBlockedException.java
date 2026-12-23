package com.teamflow.organization.exception;

import java.util.List;

import com.teamflow.organization.service.RemovalBlocker;

/** RG-ORG-07 : des responsabilités doivent être réaffectées avant le retrait (409, MEMBER_REMOVAL_BLOCKED). */
public class MemberRemovalBlockedException extends RuntimeException {

    private final List<RemovalBlocker> blockers;

    public MemberRemovalBlockedException(List<RemovalBlocker> blockers) {
        super("Member still holds responsibilities that must be reassigned first");
        this.blockers = blockers;
    }

    public List<RemovalBlocker> getBlockers() {
        return blockers;
    }
}