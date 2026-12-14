package com.mediai.senior.infrastructure.adapters.output.cognito;

import com.mediai.senior.application.ports.output.UserRolePort;

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

/** Cada rol es un grupo del User Pool. Agregar dos veces al mismo grupo no cambia nada. */
public final class CognitoUserRole implements UserRolePort {

    private final CognitoIdentityProviderClient cognito;
    private final String userPoolId;

    public CognitoUserRole(CognitoIdentityProviderClient cognito, String userPoolId) {
        this.cognito = cognito;
        this.userPoolId = userPoolId;
    }

    @Override
    public void assign(String username, String role) {
        cognito.adminAddUserToGroup(request -> request
                .userPoolId(userPoolId)
                .username(username)
                .groupName(role));
    }
}
