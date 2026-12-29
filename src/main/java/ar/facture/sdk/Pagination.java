package ar.facture.sdk;

import java.util.Map;

public final class Pagination extends ApiObject {
    public Pagination(Map<String, Object> raw) {
        super(raw);
    }

    public Integer getPage() {
        return integer("page");
    }

    public Integer getLimit() {
        return integer("limit");
    }

    public Integer getTotalCount() {
        return integer("totalCount");
    }

    public Integer getTotalPages() {
        return integer("totalPages");
    }

    public boolean isHasNextPage() {
        return bool("hasNextPage");
    }

    public boolean isHasPrevPage() {
        return bool("hasPrevPage");
    }
}
