package ar.facture.sdk;

/** Código de actividad del emisor. */
public final class Actividad extends RequestObject<Actividad> {
    public Actividad(long id) {
        set("id", id);
    }
}
