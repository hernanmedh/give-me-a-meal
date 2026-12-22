package com.givemeameal.pantry.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.identity.application.PantryOwnership;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class PantryScopeController {
    private final PantryOwnership ownership;

    @GetMapping("/v1/pantry/scope")
    ResponseEntity<Scope> scope(@AuthenticationPrincipal Jwt jwt) {
        var id = ownership.findPantry(PantrySecurityConfig.actorFrom(jwt)).orElse(null);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Scope(id));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ProblemDetail> unavailable() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Retry checking your pantry.");
        problem.setProperty("code", "PANTRY_COMPARISON_UNAVAILABLE");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore()).body(problem);
    }

    record Scope(UUID pantryScope) {}
}
