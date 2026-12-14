package com.mediai.senior.application.services;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AssignDefaultRoleServiceTest {

    @Test
    void newUsersAreOlderAdults() {
        Map<String, String> roles = new HashMap<>();

        new AssignDefaultRoleService(roles::put).execute("ana");

        assertEquals(Map.of("ana", "adulto_mayor"), roles);
    }
}
