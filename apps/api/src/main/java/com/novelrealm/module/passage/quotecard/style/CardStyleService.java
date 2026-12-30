package com.novelrealm.module.passage.quotecard.style;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.style.CardStyleController.CardStyleRequest;
import com.novelrealm.module.passage.quotecard.style.CardStyleController.UpdateCardStyleRequest;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;
import com.novelrealm.platform.web.SafeTextValidator;

@Service
@Transactional
class CardStyleService {

    private static final int LIMIT = 60;
    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final CreationReceiptService receipts;

    CardStyleService(JdbcClient jdbc, UserDirectoryService directory, CreationReceiptService receipts) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.receipts = receipts;
    }

    @Transactional(readOnly = true)
    List<CardStyleResponse> list(String email) {
        long owner = directory.requireIdByEmail(email);

        return jdbc.sql("SELECT * FROM card_style WHERE owner_id = ? ORDER BY id DESC")
                .param(owner).query(CardStyleResponse::read).list();
    }

    CardStyleResponse create(String email, CardStyleRequest request) {
        long owner = lock(email);
        var key = request.clientId() == null ? null : request.clientId().toString();

        return receipts.once(new Submission(owner, Operation.CARD_STYLE, key, owner, request),
                () -> insert(owner, request),
                id -> current(owner, id), CardStyleResponse::id);
    }

    private CardStyleResponse current(long owner, long id) {
        return jdbc.sql("SELECT * FROM card_style WHERE owner_id = ? AND id = ?").params(owner, id)
                .query(CardStyleResponse::read).optional().orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));
    }

    private CardStyleResponse insert(long owner, CardStyleRequest request) {
        if (jdbc.sql("SELECT count(*) FROM card_style WHERE owner_id = ?").param(owner).query(Integer.class).single() >= LIMIT) {
            throw new ApiException(PassageErrorKind.CARD_STYLE_LIMIT);
        }

        clearFirst(owner, request.first());
        String look = JsonMapper.shared().writeValueAsString(request.look());

        return jdbc.sql("""
                INSERT INTO card_style (owner_id, name, look, painting, first)
                VALUES (?, ?, cast(? AS jsonb), ?, ?) RETURNING *
                """).param(owner).param(name(request.name())).param(look).param(request.painting()).param(request.first())
                .query(CardStyleResponse::read).single();
    }

    CardStyleResponse update(String email, long id, UpdateCardStyleRequest request) {
        long owner = lock(email);
        var key = request.clientId() == null ? null : request.clientId().toString();

        return receipts.once(new Submission(owner, Operation.CARD_STYLE_EDIT, key, id, request),
                () -> update(owner, id, request), previous -> current(owner, previous), CardStyleResponse::id);
    }

    private CardStyleResponse update(long owner, long id, UpdateCardStyleRequest request) {
        clearFirst(owner, request.first());

        return jdbc.sql("""
                UPDATE card_style SET name = coalesce(?, name), first = coalesce(?, first)
                WHERE owner_id = ? AND id = ? RETURNING *
                """).param(request.name() == null ? null : name(request.name())).param(request.first()).param(owner).param(id)
                .query(CardStyleResponse::read).optional().orElseThrow(() -> new ApiException(PassageErrorKind.CARD_STYLE_NOT_FOUND));
    }

    void delete(String email, long id) {
        long owner = lock(email);
        jdbc.sql("DELETE FROM card_style WHERE owner_id = ? AND id = ?").params(owner, id).update();
    }

    @EventListener
    void forget(AccountDeletedEvent event) {
        jdbc.sql("DELETE FROM card_style WHERE owner_id = ?").param(event.userId()).update();
    }

    private long lock(String email) {
        long owner = directory.requireIdByEmail(email);
        directory.lockWriter(owner);

        return owner;
    }

    private void clearFirst(long owner, @Nullable Boolean first) {
        if (Boolean.TRUE.equals(first)) {
            jdbc.sql("UPDATE card_style SET first = false WHERE owner_id = ? AND first").param(owner).update();
        }
    }

    private static String name(String value) {
        String cleaned = SafeTextValidator.words(value);

        if (cleaned == null || cleaned.codePoints().anyMatch(Character::isISOControl)) {
            throw new ApiException(PassageErrorKind.CARD_STYLE_NAME);
        }

        return cleaned;
    }
}
