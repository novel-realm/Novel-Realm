package com.novelrealm.module.catalog.extension;

import com.novelrealm.module.catalog.failure.CatalogErrorKind;
import com.novelrealm.platform.web.ApiException;

/** A key the index of the extensions does not list, such as {@code legacy}. */
public class UnknownSourceException extends ApiException {

    private static final long serialVersionUID = 1L;

    public UnknownSourceException() {
        super(CatalogErrorKind.SOURCE_UNKNOWN);
    }
}
