package com.novelrealm.module.catalog.edition;

/**
 * An edition of a work: the novel as one source publishes it.
 *
 * @param novelId  the work it is an edition of
 * @param source   the family key of the source, such as {@code chikari}, or its fixed name in a repository
 * @param address  the address of the novel at its source
 * @param language the language it is written in, such as {@code en}
 */
public record EditionResponse(
        Long id,
        Long novelId,
        String source,
        String address,
        String language) {

    static EditionResponse from(EditionEntity edition) {
        return new EditionResponse(
                edition.getId(),
                edition.getNovelId(),
                edition.getSource(),
                edition.getAddress(),
                edition.getLanguage());
    }
}
