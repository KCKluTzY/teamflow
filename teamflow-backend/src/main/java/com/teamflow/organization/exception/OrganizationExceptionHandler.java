package com.teamflow.organization.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Même format d'erreur que le reste de l'API : ProblemDetail avec un champ "code" stable. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class OrganizationExceptionHandler {

    private static ProblemDetail problem(HttpStatus status, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }

    @ExceptionHandler(OrganizationNotFoundException.class)
    ProblemDetail handleNotFound(OrganizationNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Organization not found", e.getMessage(), "ORGANIZATION_NOT_FOUND");
    }

    @ExceptionHandler(InsufficientRoleException.class)
    ProblemDetail handleInsufficientRole(InsufficientRoleException e) {
        return problem(HttpStatus.FORBIDDEN, "Insufficient role", e.getMessage(), "INSUFFICIENT_ROLE");
    }

    @ExceptionHandler(AccountNotFoundException.class)
    ProblemDetail handleAccountNotFound(AccountNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Account not found", e.getMessage(), "USER_NOT_FOUND");
    }

    @ExceptionHandler(MemberNotFoundException.class)
    ProblemDetail handleMemberNotFound(MemberNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Member not found", e.getMessage(), "MEMBER_NOT_FOUND");
    }

    @ExceptionHandler(AlreadyMemberException.class)
    ProblemDetail handleAlreadyMember(AlreadyMemberException e) {
        return problem(HttpStatus.CONFLICT, "Already a member", e.getMessage(), "ALREADY_MEMBER");
    }

    @ExceptionHandler(LastOwnerProtectedException.class)
    ProblemDetail handleLastOwner(LastOwnerProtectedException e) {
        return problem(HttpStatus.CONFLICT, "Last owner protected", e.getMessage(), "LAST_OWNER_PROTECTED");
    }

    @ExceptionHandler(SelfOwnershipTransferException.class)
    ProblemDetail handleSelfOwnershipTransfer(SelfOwnershipTransferException e) {
        return problem(HttpStatus.CONFLICT, "Self ownership transfer", e.getMessage(), "SELF_OWNERSHIP_TRANSFER");
    }

    @ExceptionHandler(MemberRemovalBlockedException.class)
    ProblemDetail handleRemovalBlocked(MemberRemovalBlockedException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Member removal blocked", e.getMessage(),
                "MEMBER_REMOVAL_BLOCKED");
        problem.setProperty("blockers", e.getBlockers()); // la liste des projets concernés, pour l'interface
        return problem;
    }
}