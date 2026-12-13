package com.mediai.senior.infrastructure.adapters.input.lambda;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Map;
import java.util.function.Function;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.mediai.senior.application.ports.input.AssignDefaultRoleUseCase;
import com.mediai.senior.infrastructure.config.Dependencies;

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

/**
 * Cognito lo llama cuando alguien confirma su correo, y exige que se le devuelva el mismo evento.
 * Por eso se recibe como mapa: no se pierde ningún campo.
 */
public class PostConfirmationHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {

    private static final Logger LOG = System.getLogger(PostConfirmationHandler.class.getName());

    /** El mismo trigger también se dispara al recuperar la contraseña. */
    private static final String SIGN_UP = "PostConfirmation_ConfirmSignUp";

    private final Function<String, AssignDefaultRoleUseCase> assignDefaultRole;

    /** La usa Lambda. */
    public PostConfirmationHandler() {
        this(new Dependencies().cognito());
    }

    private PostConfirmationHandler(CognitoIdentityProviderClient cognito) {
        this(userPoolId -> Dependencies.assignDefaultRole(cognito, userPoolId));
    }

    /** @param assignDefaultRole recibe el id del User Pool */
    PostConfirmationHandler(Function<String, AssignDefaultRoleUseCase> assignDefaultRole) {
        this.assignDefaultRole = assignDefaultRole;
    }

    @Override
    public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
        if (SIGN_UP.equals(event.get("triggerSource"))) {
            try {
                assignDefaultRole.apply((String) event.get("userPoolId")).execute((String) event.get("userName"));
            } catch (RuntimeException e) {
                // El usuario ya quedó confirmado. Fallar aquí le mostraría un error sin arreglar nada, y
                // ninguna ruta depende todavía del grupo. Sin el usuario ni el evento en el registro.
                LOG.log(Level.ERROR, "No se pudo asignar el rol inicial", e);
            }
        }
        return event;
    }
}
