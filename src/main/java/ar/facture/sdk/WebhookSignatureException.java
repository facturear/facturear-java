package ar.facture.sdk;

/** El aviso no está firmado por facture.ar, o es viejo. No lo proceses. */
public class WebhookSignatureException extends FacturearException {
    public WebhookSignatureException(String message) {
        super(message);
    }
}
