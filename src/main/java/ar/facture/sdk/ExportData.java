package ar.facture.sdk;

/** Datos del cliente del exterior, para la Factura E. */
public final class ExportData extends RequestObject<ExportData> {
    /** {@code country} es el código de país de ARCA (212 es Estados Unidos) y {@code countryCuit}, su CUIT país. */
    public ExportData(int country, long countryCuit, String clientAddress) {
        set("country", country);
        set("countryCuit", countryCuit);
        set("clientAddress", clientAddress);
    }

    /** 1 bienes, 2 servicios, 4 otros. */
    public ExportData kind(int kind) {
        return set("kind", kind);
    }

    public ExportData taxId(String taxId) {
        return set("taxId", taxId);
    }

    /** 1 español, 2 inglés, 3 portugués. */
    public ExportData language(int language) {
        return set("language", language);
    }

    public ExportData paymentDate(String paymentDate) {
        return set("paymentDate", paymentDate);
    }

    public ExportData paymentTerms(String paymentTerms) {
        return set("paymentTerms", paymentTerms);
    }

    public ExportData incoterms(String incoterms) {
        return set("incoterms", incoterms);
    }

    public ExportData incotermsDetail(String incotermsDetail) {
        return set("incotermsDetail", incotermsDetail);
    }

    /** {@code S} o {@code N}. */
    public ExportData permit(String permit) {
        return set("permit", permit);
    }

    public ExportData paidInSameCurrency(boolean paidInSameCurrency) {
        return set("paidInSameCurrency", paidInSameCurrency);
    }

    public ExportData commercialNotes(String commercialNotes) {
        return set("commercialNotes", commercialNotes);
    }
}
