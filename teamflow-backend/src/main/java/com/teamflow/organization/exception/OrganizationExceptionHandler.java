package com.teamflow.organization.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class OrganizationExceptionHandler {

    @ExceptionHandler(OrganizationNotFoundException.class)
    ProblemDetail handleNotFound(OrganizationNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problem.setTitle("Organization not found");
        problem.setProperty("code", "ORGANIZATION_NOT_FOUND");
        return problem;
    }

    @ExceptionHandler(InsufficientRoleException.class)
    ProblemDetail handleInsufficientRole(InsufficientRoleException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage());
        problem.setTitle("Insufficient role");
        problem.setProperty("code", "INSUFFICIENT_ROLE");
        return problem;
    }
}