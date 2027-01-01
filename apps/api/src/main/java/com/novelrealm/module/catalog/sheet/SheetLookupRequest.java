package com.novelrealm.module.catalog.sheet;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;

/** The novels of a page of results of sources, to say which of them are known here. */
public record SheetLookupRequest(@NotNull @Size(max = 50) List<@NotNull @Valid SheetAddressRequest> entries) {

    /**
     * A novel at a source.
     *
     * @param source  the key of the source, such as {@code chikari}, or its fixed name, such as
     *                {@code lnreader:royalroad}; one of another form finds nothing
     * @param address the address of the novel at the source, as a report stores it
     */
    public record SheetAddressRequest(
            @NotBlank @Size(max = SourceKeyValidator.MAX_LENGTH) String source,
            @NotBlank @Size(max = SiteAddressValidator.MAX_LENGTH) String address) {}
}
