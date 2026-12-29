package ar.facture.sdk;

import java.util.Objects;

/** Código de Autorización Electrónico de ARCA. */
public final class Cae {
    private final String cae;
    private final String expiresAt;

    public Cae(String cae, String expiresAt) {
        this.cae = cae;
        this.expiresAt = expiresAt;
    }

    public String getCae() {
        return cae;
    }

    /** Vencimiento, AAAAMMDD. */
    public String getExpiresAt() {
        return expiresAt;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Cae && ((Cae) other).cae.equals(cae) && ((Cae) other).expiresAt.equals(expiresAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cae, expiresAt);
    }

    @Override
    public String toString() {
        return cae + " (vence " + expiresAt + ")";
    }
}
