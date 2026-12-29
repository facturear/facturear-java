package ar.facture.sdk;

import java.util.Map;

/** Una anulación encolada. */
public final class QueuedCreditNote extends Queued {
    public QueuedCreditNote(Map<String, Object> raw) {
        super(raw);
    }

    /** La factura que se anula, por ejemplo "Factura C 0003-00000012". */
    public String getVoids() {
        return string("voids");
    }
}
