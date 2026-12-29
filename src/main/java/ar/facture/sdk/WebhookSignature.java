package ar.facture.sdk;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class WebhookSignature {
    private WebhookSignature() {}

    static WebhookPayload verify(byte[] rawBody, String signature, String secret, Duration tolerance, Instant now) {
        if (secret == null || secret.isEmpty()) throw new WebhookSignatureException("Falta el secreto de firma (whsec_...)");
        String timestamp = null;
        List<String> received = new ArrayList<>();
        for (String part : (signature == null ? "" : signature).split(",")) {
            String[] pair = part.strip().split("=", 2);
            if (pair.length < 2 || pair[1].isEmpty()) continue;
            if (pair[0].equals("t") && pair[1].matches("[0-9]{1,18}")) timestamp = pair[1];
            if (pair[0].equals("v1")) received.add(pair[1]);
        }
        if (timestamp == null || received.isEmpty()) throw new WebhookSignatureException("El header Facturear-Signature falta o está mal formado");

        byte[] expected = hmac(secret, timestamp, rawBody).getBytes(StandardCharsets.US_ASCII);
        boolean matches = false;
        for (String value : received) {
            // MessageDigest.isEqual compara en tiempo constante
            matches |= MessageDigest.isEqual(expected, value.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        }
        if (!matches) throw new WebhookSignatureException("La firma no coincide");

        long age = Math.abs(now.getEpochSecond() - Long.parseLong(timestamp));
        if (tolerance.getSeconds() > 0 && age > tolerance.getSeconds()) throw new WebhookSignatureException("El aviso es demasiado viejo");
        try {
            return new WebhookPayload(Json.object(rawBody));
        } catch (IOException e) {
            throw new FacturearException("El aviso no es un objeto JSON", e);
        }
    }

    private static String hmac(String secret, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
            StringBuilder hex = new StringBuilder();
            for (byte b : mac.doFinal(body)) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
