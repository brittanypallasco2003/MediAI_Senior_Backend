package com.mediai.senior.infrastructure.adapters.input.lambda;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.services.AssignDefaultRoleService;

class PostConfirmationHandlerTest {

    private final List<String> assigned = new ArrayList<>();
    private final PostConfirmationHandler handler = new PostConfirmationHandler(pool -> new AssignDefaultRoleService(
            (username, role) -> assigned.add(pool + "/" + username + "/" + role)));

    @Test
    void assignsTheRoleAndReturnsTheSameEvent() {
        Map<String, Object> event = event("PostConfirmation_ConfirmSignUp");

        assertSame(event, handler.handleRequest(event, null));
        assertEquals(List.of("pool-1/ana/adulto_mayor"), assigned);
    }

    @Test
    void doesNothingWhenRecoveringAPassword() {
        handler.handleRequest(event("PostConfirmation_ConfirmForgotPassword"), null);

        assertEquals(List.of(), assigned);
    }

    @Test
    void aFailureDoesNotBlockTheUser() {
        Map<String, Object> event = event("PostConfirmation_ConfirmSignUp");

        assertSame(event, new PostConfirmationHandler(pool -> username -> {
            throw new IllegalStateException("Cognito no responde");
        }).handleRequest(event, null));
    }

    private static Map<String, Object> event(String trigger) {
        return Map.of("triggerSource", trigger, "userPoolId", "pool-1", "userName", "ana", "response", Map.of());
    }
}
