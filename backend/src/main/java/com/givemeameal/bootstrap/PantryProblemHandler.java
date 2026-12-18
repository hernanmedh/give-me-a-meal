package com.givemeameal.bootstrap;

import com.givemeameal.pantry.application.PantryCommandExecutor.CommandConflict;
import com.givemeameal.pantry.application.PantryCommandExecutor.PantryNotFound;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class PantryProblemHandler {
    private static final Logger LOG = LoggerFactory.getLogger(PantryProblemHandler.class);
    private static final Set<String> RETRYABLE_SQL_STATES = Set.of("55P03", "40001", "40P01");

    @ExceptionHandler(CommandConflict.class)
    ProblemDetail commandConflict() {
        return problem(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "This command key is already in use.");
    }

    @ExceptionHandler(PantryNotFound.class)
    ProblemDetail pantryNotFound() {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "The requested resource was not found.");
    }

    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    ProblemDetail invalidRequest() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Check the request format and required fields.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail persistenceFailure(RuntimeException error) {
        String sqlState = sqlState(error);
        if (sqlState != null && RETRYABLE_SQL_STATES.contains(sqlState)) {
            return problem(HttpStatus.SERVICE_UNAVAILABLE, "WRITE_BUSY", "Retry the same request with the same command key.");
        }
        UUID correlationId = UUID.randomUUID();
        LOG.error("Pantry persistence failure, correlationId={}, SQLSTATE={}", correlationId, sqlState);
        var response = problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "The request could not be completed.");
        response.setProperty("correlationId", correlationId);
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }

    private static String sqlState(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
