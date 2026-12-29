package ar.facture.sdk;

/** Eventos que puede avisar un webhook. */
public final class WebhookEvent {
    public static final String INVOICE_COMPLETED = "invoice.completed";
    public static final String INVOICE_FAILED = "invoice.failed";
    public static final String BATCH_COMPLETED = "batch.completed";
    public static final String DRAFT_REVIEW_REQUIRED = "draft.review_required";
    public static final String DFE_MESSAGE_RECEIVED = "dfe.message.received";
    public static final String TAX_ACCOUNT_UPDATED = "tax_account.updated";

    private WebhookEvent() {}
}
