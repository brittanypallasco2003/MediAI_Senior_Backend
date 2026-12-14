# MediAI Senior: backend

Lee la foto de una receta médica, calcula las horas de las tomas y las explica con voz, en frases cortas para adultos mayores.

Java 25, Gradle y AWS SAM. Amazon Nova Pro, en Bedrock, solo transcribe la foto. Java comprueba los datos contra el texto copiado y calcula las horas, las fechas y las frases.

## Estructura

| Carpeta | Contenido |
|---|---|
| `domain/` | Reglas puras: horas, vigencia, comparación de medicinas y frases. Interfaces de persistencia |
| `application/` | Casos de uso (`ports/input`), lo que necesitan de afuera (`ports/output`) y su implementación (`services`) |
| `infrastructure/` | `Handler` HTTP, trigger de Cognito, adaptadores de AWS y `config/Dependencies`, que arma todo |

## Probar y desplegar

```bash
./gradlew test                              
sam validate --lint
sam build
sam deploy --stack-name mediai-senior-backend \
  --resolve-s3 --capabilities CAPABILITY_IAM --confirm-changeset \
  --parameter-overrides 'OrigenPWA='
```

Antes del primer despliegue, comprobar en la consola de Bedrock que el modelo `us.amazon.nova-pro-v1:0` responde en la cuenta.

Para ver cómo lee el modelo real una carpeta de fotos **ficticias** (usa la cuenta de AWS y tiene costo):

```bash
MEDIAI_FOTOS=/ruta/fotos AWS_PROFILE=perfil ./gradlew test --tests '*LiveReadingTest' -i
```

`OrigenPWA` admite varios orígenes separados por comas, sin espacios ni barra final. El despliegue automático los toma de la variable `ORIGEN_PWA` del repositorio en GitHub.

### Tests y despliegue automáticos

| Acción | Cuándo corre | Qué hace |
|---|---|---|
| `.github/workflows/tests.yml` | Al abrir un PR hacia `dev` o `main` y con cada push a ese PR | Pasa los tests. No entra a AWS |
| `.github/workflows/deploy.yml` | Con cada merge en `dev` o en `main` | Valida el template, construye y despliega en `mediai-senior-backend` |

Las dos ramas despliegan en la misma pila, con los mismos datos: queda el último despliegue. Por eso todo entra primero en `dev` y después pasa a `main`.

Una regla de GitHub protege `dev` y `main`: todo entra por PR y el merge se bloquea hasta que pase `tests`. Está en *Settings → Rules* del repositorio.


### Para evaluar a cualquier hora

Una toma se puede marcar desde una hora antes hasta una hora después. Con una medicina "cada 8 horas", eso deja muchas horas del día sin nada que marcar. La primera toma se puede marcar al confirmar si se elige la hora actual. Para probar "¿Qué me toca ahora?" y "Ya me la tomé" en cualquier momento, conviene una receta **ficticia** que incluya:

> Lágrimas artificiales. 1 gota en cada ojo, cada 2 horas, por 5 días.

Cada 2 horas siempre hay una toma dentro del margen.

## Inicio de sesión

Con Cognito, con correo y contraseña. El despliegue entrega `UserPoolId` y `ClienteWebId`.

| Caso | Llamadas a Cognito |
|---|---|
| Crear la cuenta | `SignUp` con el correo y la contraseña → `ConfirmSignUp` con el código que llega al correo → entrar |
| Entrar | `InitiateAuth` (`USER_SRP_AUTH`) → `RespondToAuthChallenge` (`PASSWORD_VERIFIER`) |
| Pedir otro código de registro | `ResendConfirmationCode` |
| Olvidó la contraseña | `ForgotPassword` → `ConfirmForgotPassword` con el código y la contraseña nueva |

- SRP comprueba la contraseña sin enviarla. El cálculo lo hace una librería, como `aws-amplify`: no conviene programarlo a mano.
- La contraseña necesita 10 caracteres o más. No exige mayúsculas, números ni símbolos.
- La sesión dura 30 días con el refresh token. El access token dura 1 hora.
- Los códigos los envía Cognito desde `no-reply@verificationemail.com`, con un cupo diario bajo. Si se agota, responde `LimitExceededException`. Para enviar más hace falta SES fuera del sandbox.

## API

Todas las rutas exigen `Authorization: Bearer <access token>`. Sin un token válido responden 401.

- Todas las peticiones deben llevar la zona horaria del celular, para que "ahora" sea la hora de la persona:

  ```js
  headers: { 'X-Time-Zone': Intl.DateTimeFormat().resolvedOptions().timeZone }  // "Europe/Madrid"
  ```

  Sin este encabezado se usa la hora de Colombia (`America/Bogota`). Con una zona que no existe, responde 400.
- Las fechas y horas van sin zona y son las del reloj de la persona. Se muestran y se devuelven tal cual: `toISOString()` las cambiaría a UTC.
- Donde aparece `message`, trae `phrases` (texto para mostrar, en orden) y `audioUrl` (enlace a un MP3 con esas mismas frases). `audioUrl` sirve durante 1 hora y es `null` si no se pudo generar la voz: en ese caso se muestra solo el texto.
- Los `medicineId` y `prescriptionId` son UUID que entrega la API.
- Un campo que no existe en el cuerpo de la petición responde 400, con la lista de los que se aceptan.

### 1. `GET /prescriptions/upload-url`: pedir dónde subir la foto

 Cada llamada entrega un `prescriptionId` y un enlace nuevos. Responde 200:

```json
{ "prescriptionId": "bc248353-…", "uploadUrl": "https://…" }
```

La foto se sube directo a S3, antes de 5 minutos y **sin** el encabezado `Authorization`:

```js
await fetch(uploadUrl, { method: 'PUT', headers: { 'Content-Type': 'image/jpeg' }, body: foto })
```

`Content-Type` debe ser exactamente `image/jpeg`, porque va en la firma. La foto puede pesar hasta 3,5 MB: hay que comprimirla antes.

### 2. `POST /prescriptions/{prescriptionId}/reading`: leer la foto

`attempt` es el número de foto que lleva el usuario, desde 1. Cada foto nueva necesita su propio `GET /prescriptions/upload-url`.

```json
{ "attempt": 1 }
```

```json
{
  "outcome": "LEGIBLE",
  "message": { "phrases": ["Encontré 2 medicinas: Losartán y Metformina."], "audioUrl": "https://…" },
  "medicines": [
    { "name": "Losartán", "dose": "1 tableta", "form": "PILL" },
    { "name": "Metformina", "dose": "1 tableta", "form": "PILL" }
  ]
}
```

`medicines` es lo que se leyó, para mostrarlo antes de confirmar. Va vacía cuando el `outcome` no es `LEGIBLE`: una foto ilegible no devuelve ningún dato de la receta. `dose` puede ser `null` si la receta no la traía escrita.

| `outcome` | Qué hacer |
|---|---|
| `LEGIBLE` | Preguntar si es correcto. La lectura sin confirmar vence a las 24 horas |
| `RETAKE_PHOTO` | Pedir otra foto, con `attempt` más 1 |
| `ASK_FOR_HELP` | Desde el segundo intento: dejar de insistir |

Puede tardar hasta 29 segundos. Si falla con 500, se puede repetir con el mismo `prescriptionId`: una foto ya leída no se vuelve a leer.

### 3. `POST /prescriptions/{prescriptionId}/confirmation`: el usuario dijo "Sí, es correcto"

```json
{ "replacedPrescriptionId": null, "answer": null, "firstDoseAt": null }
```

- `replacedPrescriptionId`: la receta elegida en "Cambiar esta receta". Sin este campo, la nueva se suma a las demás.
- `answer`: `"YES"` o `"NO"`, solo después de recibir `ASK_CHANGE`.
- `firstDoseAt`: cuándo es la primera toma, por ejemplo `"2026-12-14T09:20:00"`, solo después de recibir `ASK_FIRST_DOSE`. Es la hora de la persona, sin zona, entre una hora antes y 24 horas después de ahora. Si no cumple, responde 400.

Las preguntas llegan de a una. Si ya se respondió `ASK_CHANGE`, la llamada con `firstDoseAt` repite también el mismo `answer`.

Responde `outcome` y `message`:

| `outcome` | Significado |
|---|---|
| `CONFIRMED` | Quedó guardada |
| `ALREADY_SAVED` | Todo era igual a lo que ya toma |
| `ASK_CHANGE` | **No se guardó nada.** El mensaje pregunta si el médico hizo el cambio. Se muestran los botones "Sí" y "No" y se repite la llamada con `answer` |
| `ASK_FIRST_DOSE` | **No se guardó nada.** El mensaje pregunta cuándo es la primera toma. Se repite la llamada con `firstDoseAt` |
| `KEPT_CURRENT` | Respondió que no: sigue con lo anterior |

Las demás tomas se cuentan desde la primera: "cada 8 horas" desde las 9:20 son las 9:20, 17:20 y 1:20. Es una sola hora para todas las medicinas nuevas de la receta. No se pregunta por las que van con comidas, las que son solo si hay un síntoma, las que no tienen un intervalo claro ("5 veces al día") ni las que ya tienen horario. Si solo cambió la cantidad, la medicina sigue con el ritmo que traía.

### 4. `GET /medicines?speed=normal|slow`: las medicinas vigentes

```json
{
  "steps": [{
    "stepNumber": 1, "totalSteps": 2,
    "prescriptionId": "bc248353-…", "medicineId": "0f6c…",
    "name": "Losartán", "dose": "1 tableta", "frequency": "cada 8 horas",
    "form": "PILL",
    "hours": ["09:20:00", "17:20:00", "01:20:00"],
    "mealMoments": [],
    "nextDose": { "dateTime": "2026-12-14T17:20:00", "mealMoment": null },
    "lastDose": "2026-12-19T01:20:00",
    "message": { "phrases": ["Tome una pastilla de Losartán."], "audioUrl": "https://…" }
  }]
}
```

- `steps` está vacía si no hay tratamiento vigente.
- `name` y `dose` son los de la medicina guardada, para armar la lista sin tener que leer las frases. `dose` puede ser `null`.
- `form`: `PILL`, `CAPSULE`, `SYRUP`, `DROPS`, `CREAM`, `INHALER`, `INJECTION` u `OTHER`.
- `nextDose`: la próxima toma sin marcar, desde una hora antes de ahora. Es lo que se muestra como hora de la medicina. Es `null` si no tiene hora fija o si ya no le quedan tomas. Si `mealMoment` no es `null`, la hora es solo de referencia y no se muestra.
- `lastDose`: la última toma del tratamiento. Después de ella no hay más, aunque `hours` o `mealMoments` traigan horas posteriores ese día. Es `null` si la receta no indica duración o si no tiene hora fija.
- `frequency`: la frecuencia tal como está escrita en la receta; puede ser `null`.
- `hours` y `mealMoments` son para los íconos. `hours` también va vacía si las horas cambian de un día a otro, como en "cada 10 horas": eso no significa que no tenga hora fija.
- `mealMoments`: `FASTING`, `BEFORE_BREAKFAST`, `BREAKFAST`, `AFTER_BREAKFAST`, `BEFORE_LUNCH`, `LUNCH`, `AFTER_LUNCH`, `BEFORE_DINNER`, `DINNER`, `AFTER_DINNER` o `BEDTIME`.

### 5. `GET /doses/current`: "¿Qué me toca ahora?"

```json
{
  "doses": [{
    "medicineId": "0f6c…", "name": "Losartán", "dose": "1 tab", "form": "PILL",
    "dateTime": "2026-12-14T14:00:00", "mealMoment": null
  }],
  "message": { "phrases": ["…"], "audioUrl": "https://…" }
}
```

`doses` trae lo que falta marcar, desde una hora antes hasta una hora después. Si está vacía, el mensaje anuncia la próxima. Si `mealMoment` no es `null`, la hora de `dateTime` es solo de referencia y no se le muestra al usuario.

### 6. `POST /doses`: "Ya me la tomé"

Con los valores de `GET /doses/current`, sin modificarlos:

```json
{ "medicineId": "0f6c…", "dateTime": "2026-12-14T14:00:00" }
```

Responde 204 sin cuerpo. Repetir la llamada no duplica la toma.

### 7. `GET /doses?days=7`: el historial de tomas

`days` es opcional: cuántos días hacia atrás, contando hoy, entre 1 y 30 (lo que dura una toma guardada). Sin el parámetro son 7.

```json
{
  "from": "2026-12-09",
  "to": "2026-12-15",
  "doses": [
    {
      "medicineId": "0f6c…", "medicineName": "Losartán", "dose": "1 tableta",
      "date": "2026-12-14", "scheduledAt": "2026-12-14T14:00:00",
      "administeredAt": "2026-12-14T14:05:00", "status": "TAKEN"
    },
    {
      "medicineId": "0f6c…", "medicineName": "Losartán", "dose": "1 tableta",
      "date": "2026-12-14", "scheduledAt": "2026-12-14T22:00:00",
      "administeredAt": null, "status": "WITHOUT_REGISTRATION"
    }
  ]
}
```

- Vienen de la más reciente a la más antigua.
- `status` es `TAKEN` cuando hay registro, y `WITHOUT_REGISTRATION` cuando la toma estaba programada y nadie la marcó. **Sin registro no significa que no se la haya tomado**: solo que no quedó marcada.
- Una toma pasa a `WITHOUT_REGISTRATION` cuando cierra su margen de una hora. Antes de eso todavía se puede marcar y no aparece en el historial.
- Solo incluye el tratamiento vigente. Las tomas de recetas ya terminadas o cambiadas no aparecen.

### Errores

```json
{ "error": "PRESCRIPTION_NOT_FOUND", "message": "No encontramos esa receta." }
```

| Estado | `error` | Causa |
|---|---|---|
| 400 | `INVALID_REQUEST` | Falta un campo, no cumple el formato o no existe; `message` es para quien programa |
| 401 | (lo responde API Gateway) | Token ausente o vencido |
| 404 | `PRESCRIPTION_NOT_FOUND` | No existe, es de otra persona, venció sin confirmar o la foto no se subió |
| 404 | `DOSE_NOT_FOUND` | Esa toma no está en la ventana actual |
| 409 | `PRESCRIPTION_NOT_CONFIRMABLE` | Ya se cambió por otra |
| 422 | `INVALID_PHOTO` | Pesa más de 3,5 MB o no es JPEG, PNG ni WebP |
| 429 | (lo responde API Gateway) | Demasiadas peticiones |
| 500 | `INTERNAL_ERROR` | Se puede reintentar |

Una foto ilegible **no** es un error: responde 200 con `RETAKE_PHOTO` o `ASK_FOR_HELP`.

## Datos

| Dato | Se borra |
|---|---|
| Fotos | A los 7 días |
| Audios | A los 30 días |
| Lecturas sin confirmar | A las 24 horas |
| Recetas terminadas o cambiadas, y tomas | A los 30 días. Una receta sin fecha final no se borra sola |

Los registros no incluyen recetas, fotos, correos ni tokens. El perfil `us.` de Bedrock puede procesar la foto en otra Región de EE. UU.
