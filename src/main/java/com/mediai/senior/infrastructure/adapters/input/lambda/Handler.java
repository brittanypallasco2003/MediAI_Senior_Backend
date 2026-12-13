package com.mediai.senior.infrastructure.adapters.input.lambda;

import java.util.Map;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;

public class Handler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent input, Context context) {
        String ruta = input.getRouteKey(); // "GET /hola"
        return switch (ruta) {
            case "GET /hola" -> respuesta(200, "{\"mensaje\":\"Hola desde Java\"}");
            default -> respuesta(404, "{\"error\":\"Ruta no encontrada\"}");
        };
    }

    private static APIGatewayV2HTTPResponse respuesta(int estado, String cuerpo) {
        return APIGatewayV2HTTPResponse.builder()
                .withStatusCode(estado)
                .withHeaders(Map.of("Content-Type", "application/json"))
                .withBody(cuerpo)
                .build();
    }

}
