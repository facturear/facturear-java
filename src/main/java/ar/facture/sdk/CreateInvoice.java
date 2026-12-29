package ar.facture.sdk;

import java.math.BigDecimal;
import java.util.List;

/** Una factura para emitir. Solo {@code impTotal} es obligatorio: el resto sale de la configuración del CUIT. */
public final class CreateInvoice extends RequestObject<CreateInvoice> {
    /** Total, con IVA y tributos incluidos. Con centavos: {@code new BigDecimal("15000.50")}. */
    public CreateInvoice(BigDecimal impTotal) {
        set("impTotal", impTotal);
    }

    public CreateInvoice(long impTotal) {
        set("impTotal", impTotal);
    }

    /** CUIT emisor. Si no se manda, se usa el CUIT por defecto de la cuenta. */
    public CreateInvoice cuit(String cuit) {
        return set("cuit", cuit);
    }

    public CreateInvoice cuitId(String cuitId) {
        return set("cuitId", cuitId);
    }

    public CreateInvoice description(String description) {
        return set("description", description);
    }

    /** Código de ARCA, ver {@link DocType}. Por defecto 99, consumidor final. */
    public CreateInvoice docTipo(int docTipo) {
        return set("docTipo", docTipo);
    }

    public CreateInvoice docNro(long docNro) {
        return set("docNro", docNro);
    }

    /** Condición frente al IVA del receptor: 1 responsable inscripto, 5 consumidor final, 6 monotributo. */
    public CreateInvoice condicionIVAReceptorId(int condicionIVAReceptorId) {
        return set("condicionIVAReceptorId", condicionIVAReceptorId);
    }

    public CreateInvoice clientName(String clientName) {
        return set("clientName", clientName);
    }

    public CreateInvoice clientAddress(String clientAddress) {
        return set("clientAddress", clientAddress);
    }

    /** {@code contado}, {@code cuenta_corriente}, {@code tarjeta_debito}, {@code tarjeta_credito}, {@code transferencia}, {@code cheque} u {@code otra}. */
    public CreateInvoice condicionVenta(String condicionVenta) {
        return set("condicionVenta", condicionVenta);
    }

    /** Manda el PDF a estos mails cuando ARCA autoriza (hasta 5). */
    public CreateInvoice emailTo(List<String> emailTo) {
        return set("emailTo", emailTo);
    }

    /** Código de ARCA, ver {@link InvoiceType}. */
    public CreateInvoice invoiceType(int invoiceType) {
        return set("invoiceType", invoiceType);
    }

    public CreateInvoice ptoVta(int ptoVta) {
        return set("ptoVta", ptoVta);
    }

    /** 1 productos, 2 servicios, 3 los dos. */
    public CreateInvoice concepto(int concepto) {
        return set("concepto", concepto);
    }

    /** Fecha del comprobante, AAAAMMDD. */
    public CreateInvoice cbteFch(String cbteFch) {
        return set("cbteFch", cbteFch);
    }

    public CreateInvoice fchServDesde(String fchServDesde) {
        return set("fchServDesde", fchServDesde);
    }

    public CreateInvoice fchServHasta(String fchServHasta) {
        return set("fchServHasta", fchServHasta);
    }

    public CreateInvoice fchVtoPago(String fchVtoPago) {
        return set("fchVtoPago", fchVtoPago);
    }

    /** Moneda, código de ARCA: PES, DOL, 060 (euro). */
    public CreateInvoice monId(String monId) {
        return set("monId", monId);
    }

    public CreateInvoice monCotiz(BigDecimal monCotiz) {
        return set("monCotiz", monCotiz);
    }

    public CreateInvoice monCotiz(long monCotiz) {
        return set("monCotiz", monCotiz);
    }

    /** Datos del cliente del exterior, para la Factura E. */
    public CreateInvoice export(ExportData export) {
        return set("export", export);
    }

    public CreateInvoice impNeto(BigDecimal impNeto) {
        return set("impNeto", impNeto);
    }

    public CreateInvoice impNeto(long impNeto) {
        return set("impNeto", impNeto);
    }

    public CreateInvoice impIVA(BigDecimal impIVA) {
        return set("impIVA", impIVA);
    }

    public CreateInvoice impIVA(long impIVA) {
        return set("impIVA", impIVA);
    }

    public CreateInvoice impTrib(BigDecimal impTrib) {
        return set("impTrib", impTrib);
    }

    public CreateInvoice impTrib(long impTrib) {
        return set("impTrib", impTrib);
    }

    public CreateInvoice impTotConc(BigDecimal impTotConc) {
        return set("impTotConc", impTotConc);
    }

    public CreateInvoice impTotConc(long impTotConc) {
        return set("impTotConc", impTotConc);
    }

    public CreateInvoice impOpEx(BigDecimal impOpEx) {
        return set("impOpEx", impOpEx);
    }

    public CreateInvoice impOpEx(long impOpEx) {
        return set("impOpEx", impOpEx);
    }

    /** Desglose por alícuota. */
    public CreateInvoice iva(List<Iva> iva) {
        return set("iva", iva);
    }

    public CreateInvoice tributos(List<Tributo> tributos) {
        return set("tributos", tributos);
    }

    public CreateInvoice opcionales(List<Opcional> opcionales) {
        return set("opcionales", opcionales);
    }

    public CreateInvoice compradores(List<Comprador> compradores) {
        return set("compradores", compradores);
    }

    public CreateInvoice periodoAsoc(PeriodoAsoc periodoAsoc) {
        return set("periodoAsoc", periodoAsoc);
    }

    public CreateInvoice actividades(List<Actividad> actividades) {
        return set("actividades", actividades);
    }

    /** Renglones que se imprimen en el comprobante. */
    public CreateInvoice items(List<InvoiceLine> items) {
        return set("items", items);
    }

    /** Comprobantes asociados: ARCA los exige en notas de crédito y débito. */
    public CreateInvoice cbtesAsoc(List<CbteAsoc> cbtesAsoc) {
        return set("cbtesAsoc", cbtesAsoc);
    }
}
