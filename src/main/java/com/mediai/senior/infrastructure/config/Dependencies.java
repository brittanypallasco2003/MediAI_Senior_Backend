package com.mediai.senior.infrastructure.config;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import com.mediai.senior.application.ports.input.AssignDefaultRoleUseCase;
import com.mediai.senior.application.ports.output.StoragePort;
import com.mediai.senior.application.services.AssignDefaultRoleService;
import com.mediai.senior.application.services.ConfirmPrescriptionService;
import com.mediai.senior.application.services.FindPrescriptionService;
import com.mediai.senior.application.services.GetCurrentDoseService;
import com.mediai.senior.application.services.ReadPrescriptionService;
import com.mediai.senior.application.services.RegisterDoseService;
import com.mediai.senior.application.services.RequestPhotoUploadService;
import com.mediai.senior.application.services.VoiceService;
import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.MedicineMatcher;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.infrastructure.adapters.output.bedrock.BedrockPrescriptionReader;
import com.mediai.senior.infrastructure.adapters.output.cognito.CognitoUserRole;
import com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoDoseRepository;
import com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoPrescriptionRepository;
import com.mediai.senior.infrastructure.adapters.output.polly.PollySpeech;
import com.mediai.senior.infrastructure.adapters.output.s3.S3Storage;

import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.polly.PollyClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Arma los servicios con los adaptadores de AWS, una vez por arranque de la Lambda. Nada de aquí pide
 * credenciales todavía: SnapStart guarda este estado y, al restaurarlo, unas ya leídas estarían vencidas.
 */
public final class Dependencies {

    /** Lambda corre en UTC; sin esto, las horas de las tomas fallarían por 5 horas. */
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    /**
     * API Gateway corta a los 30 s. Deja tiempo para traer la foto y generar la voz, y por eso tampoco
     * se reintenta: el celular puede pedir otra vez la lectura de la misma foto.
     */
    private static final Duration READING_TIMEOUT = Duration.ofSeconds(20);

    private final Region region = Region.of(env("AWS_REGION"));
    private final AwsCredentialsProvider credentials = DefaultCredentialsProvider.builder().build();
    private final SdkHttpClient http = UrlConnectionHttpClient.builder()
            .connectionTimeout(Duration.ofSeconds(2))
            .socketTimeout(Duration.ofSeconds(5))
            .build();

    public UseCases useCases() {
        Clock clock = Clock.system(BOGOTA);
        DynamoDbClient dynamo = configure(DynamoDbClient.builder()).build();
        PrescriptionRepository prescriptions = new DynamoPrescriptionRepository(dynamo, env("TABLA"), clock);
        DoseRepository doses = new DynamoDoseRepository(dynamo, env("TABLA"), BOGOTA);
        StoragePort storage = storage();

        DoseScheduleCalculator calculator = new DoseScheduleCalculator();
        MedicineMatcher matcher = new MedicineMatcher();
        PhraseBuilder phraseBuilder = new PhraseBuilder();
        VoiceService voice = new VoiceService(new PollySpeech(configure(PollyClient.builder()).build(),
                env("VOZ"), env("MOTOR_VOZ")), storage);

        return new UseCases(
                new RequestPhotoUploadService(storage),
                new ReadPrescriptionService(prescriptions, storage, reader(), calculator, matcher, phraseBuilder,
                        voice, clock),
                new ConfirmPrescriptionService(prescriptions, matcher, phraseBuilder, voice, clock),
                new FindPrescriptionService(prescriptions, phraseBuilder, voice, clock),
                new GetCurrentDoseService(prescriptions, doses, calculator, phraseBuilder, voice, clock),
                new RegisterDoseService(prescriptions, doses, calculator, clock));
    }

    public CognitoIdentityProviderClient cognito() {
        return configure(CognitoIdentityProviderClient.builder()).build();
    }

    /** El User Pool llega en cada evento: ponerlo como variable haría que la pila dependiera de sí misma. */
    public static AssignDefaultRoleUseCase assignDefaultRole(CognitoIdentityProviderClient cognito,
            String userPoolId) {
        return new AssignDefaultRoleService(new CognitoUserRole(cognito, userPoolId));
    }

    private StoragePort storage() {
        S3Client s3 = configure(S3Client.builder()).build();
        S3Presigner presigner = S3Presigner.builder().region(region).credentialsProvider(credentials).build();
        return new S3Storage(s3, presigner, env("BUCKET"));
    }

    private BedrockPrescriptionReader reader() {
        // Cliente HTTP propio: el compartido se rinde a los 5 s sin datos, y una lectura tarda más.
        BedrockRuntimeClient bedrock = configure(BedrockRuntimeClient.builder())
                .httpClient(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(2))
                        .socketTimeout(READING_TIMEOUT)
                        .build())
                .overrideConfiguration(config -> config
                        .apiCallTimeout(READING_TIMEOUT)
                        .retryStrategy(AwsRetryStrategy.doNotRetry()))
                .build();
        return new BedrockPrescriptionReader(bedrock, env("MODELO_LECTURA"), env("GUARDRAIL_ID"),
                env("GUARDRAIL_VERSION"));
    }

    private <B extends AwsClientBuilder<B, C> & AwsSyncClientBuilder<B, C>, C> B configure(B builder) {
        return builder.region(region).credentialsProvider(credentials).httpClient(http);
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank())
            throw new IllegalStateException("Falta la variable de entorno " + name);
        return value;
    }
}
