package com.mediai.senior.application.services;

import com.mediai.senior.application.ports.input.AssignDefaultRoleUseCase;
import com.mediai.senior.application.ports.output.UserRolePort;

public final class AssignDefaultRoleService implements AssignDefaultRoleUseCase {

    private static final String DEFAULT_ROLE = "adulto_mayor";

    private final UserRolePort roles;

    public AssignDefaultRoleService(UserRolePort roles) {
        this.roles = roles;
    }

    @Override
    public void execute(String username) {
        roles.assign(username, DEFAULT_ROLE);
    }
}
