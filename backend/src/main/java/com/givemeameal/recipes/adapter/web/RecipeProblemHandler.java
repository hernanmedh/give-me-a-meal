package com.givemeameal.recipes.adapter.web;

import com.givemeameal.recipes.application.CompareRecipeAvailability.PantryUnavailable;
import com.givemeameal.recipes.application.RecordRecipeCooking.InvalidConfirmation;
import com.givemeameal.recipes.application.RecordRecipeCooking.ScopeMismatch;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(0)
@RestControllerAdvice(assignableTypes = RecipeController.class)
class RecipeProblemHandler {
    @ExceptionHandler(ScopeMismatch.class)
    ProblemDetail scopeMismatch() {
        return problem(HttpStatus.CONFLICT, "PANTRY_SCOPE_MISMATCH", "Reconnect to the pantry where you started this action.");
    }

    @ExceptionHandler(InvalidConfirmation.class)
    ProblemDetail invalidConfirmation() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_COOKING_REQUEST", "Refresh the recipe and try again.");
    }
    @ExceptionHandler(PantryUnavailable.class)
    ResponseEntity<ProblemDetail> pantryUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .body(problem(HttpStatus.SERVICE_UNAVAILABLE, "PANTRY_COMPARISON_UNAVAILABLE", "Retry checking your pantry."));
    }

    @ExceptionHandler(NotFound.class)
    ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "RECIPE_NOT_FOUND", "The requested recipe was not found.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail catalogueUnavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "RECIPE_CATALOGUE_UNAVAILABLE", "Retry loading recipes.");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String message) {
        var result = ProblemDetail.forStatusAndDetail(status, message);
        result.setProperty("code", code);
        return result;
    }
}

final class NotFound extends RuntimeException {}
