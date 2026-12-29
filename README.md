# facturear-java

SDK de [facture.ar](https://www.facture.ar) para Java. Emite facturas electrónicas de ARCA (ex AFIP) con CAE: A, B, C, E y M, con sus notas de crédito y débito.

- Sin certificados ni WSAA en tu código: el CUIT se configura una vez en facture.ar.
- No duplica facturas: cada pedido lleva una `Idempotency-Key` y los reintentos usan la misma.
- Tipos completos y dos dependencias, Jackson y OkHttp.
- Las pruebas en homologación son gratis y no tienen límite.

*In English: [below](#in-english).*

## Instalación

Necesita Java 8 o más nuevo. Se instala desde GitHub con [JitPack](https://jitpack.io). En Maven, agregá esto al `pom.xml`:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependencies>
  <dependency>
    <groupId>com.github.facturear</groupId>
    <artifactId>facturear-java</artifactId>
    <version>v0.2.0</version>
  </dependency>
</dependencies>
```

En Gradle:

```kotlin
repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    implementation("com.github.facturear:facturear-java:v0.2.0")
}
```

Creá una API key en [facture.ar/app/api-keys](https://www.facture.ar/app/api-keys) y guardala en `FACTUREAR_API_KEY`. La clave define el entorno: con `test_sk_` las facturas son de prueba, sin valor fiscal; con `prod_sk_` son comprobantes reales. Emitir en producción por API necesita un [plan pago](https://www.facture.ar/precios).

## Emitir una factura

```java
import ar.facture.sdk.*;

Facturear api = new Facturear(); // lee FACTUREAR_API_KEY

Invoice factura = api.invoices().createAndWait(
    new CreateInvoice(15000) // con centavos: new BigDecimal("15000.50")
        .description("Clase de guitarra"));

System.out.println(factura.getVoucherNumber());
Facturear.caeOf(factura).ifPresent(cae -> System.out.println(cae.getCae()));
```

Solo `impTotal` es obligatorio: el tipo de comprobante, el punto de venta y el concepto salen de la configuración de tu CUIT. Los campos tienen los nombres de ARCA y están todos en la [referencia de la API](https://docs.facture.ar/es/api-reference/index).

Una Factura B a un DNI, con el IVA discriminado y envío por mail:

```java
api.invoices().createAndWait(new CreateInvoice(12100)
    .invoiceType(InvoiceType.FACTURA_B)
    .docTipo(DocType.DNI)
    .docNro(30111222)
    .condicionIVAReceptorId(5)
    .clientName("Juan Pérez")
    .impNeto(10000)
    .impIVA(2100)
    .iva(Collections.singletonList(new Iva(IvaRate.IVA_21, 10000, 2100)))
    .emailTo(Collections.singletonList("cliente@example.com")));
```

## Reintentar sin duplicar

El SDK reintenta solo los cortes, los `5xx` y los `429`, siempre con la misma clave. Si tu proceso se puede caer en el medio, usá una clave propia, por ejemplo el número de pedido, y repetí el mismo pedido con ella:

```java
api.invoices().createAndWait(factura, "pedido-" + pedido.getId());
```

## Errores

Todos extienden `FacturearException`, que no es chequeada.

| Error | Qué pasó | Qué hacer |
| --- | --- | --- |
| `InvoiceRejectedException` | ARCA la rechazó. El motivo está en `getMessages()` | Corregila y mandala con una clave nueva |
| `BatchTimeoutException` | ARCA todavía no respondió | Seguí el lote con `api.batches().waitFor(error.getBatchId())`. No la emitas de nuevo: puede salir autorizada |
| `ApiException` | La API no aceptó el pedido: `getStatus()`, `getCode()`, `getMessage()`, `getResolution()` | Decidí según `getCode()` |
| `ConnectionException` | No hubo respuesta | Reintentá con `error.getIdempotencyKey()` |

## Todo lo que hace

| Método | Para qué |
| --- | --- |
| `invoices().create`, `createAndWait`, `createBatch` | Emitir una factura o hasta 500 juntas |
| `invoices().list`, `get`, `pdf`, `xml` | Buscar facturas y bajar el PDF o la respuesta de ARCA |
| `invoices().email` | Mandar el PDF por mail |
| `invoices().voidInvoice`, `voidAndWait` | Anular con una nota de crédito por el total |
| `batches().get`, `list`, `add`, `waitFor`, `retryItem` | Seguir y completar lotes |
| `webhooks().list`, `create`, `update`, `delete` | Administrar avisos (con clave de producción) |
| `Facturear.verifyWebhook` | Comprobar la firma de un aviso |

## Webhooks

`verifyWebhook` necesita el cuerpo tal como llegó, antes de convertirlo de JSON. Con Spring:

```java
@PostMapping("/webhooks/facturear")
ResponseEntity<Void> recibir(@RequestBody byte[] cuerpo, @RequestHeader("Facturear-Signature") String firma) {
    WebhookPayload aviso = Facturear.verifyWebhook(cuerpo, firma, System.getenv("FACTUREAR_WEBHOOK_SECRET"));
    if (aviso.getEvent().equals(WebhookEvent.INVOICE_COMPLETED)) System.out.println(aviso.raw().get("invoice"));
    return ResponseEntity.ok().build();
}
```

## In English

Java SDK for [facture.ar](https://www.facture.ar): issue Argentine electronic invoices (ARCA, formerly AFIP) and get the CAE, without handling WSAA certificates. Create a free test key at [facture.ar/app/api-keys](https://www.facture.ar/app/api-keys), set `FACTUREAR_API_KEY` and call `api.invoices().createAndWait(new CreateInvoice(15000))`. Retries reuse the same `Idempotency-Key`, so a network failure never issues the same invoice twice. Test keys run in ARCA homologation, free and without limits; production keys issue real vouchers.

## Más

- [Otros lenguajes](https://github.com/facturear)
- [Facturar desde Claude, ChatGPT o Cursor (MCP)](https://github.com/facturear/facturear-mcp)
- [Documentación](https://docs.facture.ar) y [OpenAPI](https://www.facture.ar/openapi.json)
- Ayuda: [facture.ar/soporte](https://www.facture.ar/soporte)

## Desarrollo

```bash
python3 src/test/mock_server.py &   # imita la API; no emite nada
mvn verify
```

Compila para Java 8 con cualquier JDK desde el 8. Los tests corren en Java 8, 11, 17, 21 y 25.

Licencia MIT.
