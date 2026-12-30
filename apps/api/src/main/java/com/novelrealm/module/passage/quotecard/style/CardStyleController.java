package com.novelrealm.module.passage.quotecard.style;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.passage.quotecard.recipe.CardRecipeLookRequest;

@RestController
@RequestMapping("/api/card-styles")
class CardStyleController {

    private final CardStyleService styles;

    CardStyleController(CardStyleService styles) {
        this.styles = styles;
    }

    @GetMapping
    List<CardStyleResponse> list(Authentication auth) {
        return styles.list(auth.getName());
    }

    @PostMapping
    CardStyleResponse create(@Valid @RequestBody CardStyleRequest request, Authentication auth) {
        return styles.create(auth.getName(), request);
    }

    @PatchMapping("/{id}")
    CardStyleResponse update(@PathVariable long id, @Valid @RequestBody UpdateCardStyleRequest request, Authentication auth) {
        return styles.update(auth.getName(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id, Authentication auth) {
        styles.delete(auth.getName(), id);
    }

    record CardStyleRequest(
            @NotBlank(message = "{CARD_STYLE_NAME}") @Size(max = 24, message = "{CARD_STYLE_NAME}") String name,
            @Valid @NotNull(message = "{QUOTE_CARD_INVALID_CARD}") CardRecipeLookRequest look,
            @Nullable @Size(max = 64, message = "{QUOTE_CARD_INVALID_CARD}") String painting, boolean first,
            @Nullable UUID clientId) {}

    record UpdateCardStyleRequest(@Nullable @Size(max = 24, message = "{CARD_STYLE_NAME}") String name,
            @Nullable Boolean first, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable UUID clientId) {}
}
