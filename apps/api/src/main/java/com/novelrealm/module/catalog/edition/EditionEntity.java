package com.novelrealm.module.catalog.edition;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;
import org.jspecify.annotations.Nullable;

/**
 * A novel as one source publishes it: the pair of its source, a family key or a fixed name, and its address there is
 * its identity, and its language is that of the variant of the source that lists it. One member, {@code reportedBy},
 * alone writes the fields of its work, and {@code lastReportedAt} is when a report last did. The first is null once the
 * account of that member is deleted, both are for an edition stored before the reports: the next member to report it
 * takes it over. {@code mergedAt} is null for an edition stored with its work, and the time of the merge that moved it
 * there else.
 */
@Entity
@DynamicUpdate
@Table(name = "novel_editions")
class EditionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "novel_id", nullable = false)
    private Long novelId;

    @Column(nullable = false, updatable = false)
    private String source;

    @Column(nullable = false, updatable = false)
    private String address;

    @Column(nullable = false)
    private String language;

    @Column(name = "reported_by")
    private @Nullable Long reportedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_reported_at")
    private @Nullable Instant lastReportedAt;

    @Column(name = "merged_at")
    private @Nullable Instant mergedAt;

    protected EditionEntity() {
    }

    /** The edition a member reported first, now. */
    EditionEntity(Long novelId, String source, String address, String language, Long reportedBy) {
        Instant now = Instant.now();
        this.novelId = novelId;
        this.source = source;
        this.address = address;
        this.language = language;
        this.reportedBy = reportedBy;
        this.createdAt = now;
        this.lastReportedAt = now;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    Long getId() {
        return Objects.requireNonNull(id, "The edition is not saved yet");
    }

    Long getNovelId() {
        return novelId;
    }

    String getSource() {
        return source;
    }

    String getAddress() {
        return address;
    }

    String getLanguage() {
        return language;
    }

    void correctLanguage(String language) {
        this.language = language;
    }

    /**
     * Whether a report of this member may write the fields of the work now, and records that it does: the member who
     * created the edition may, or any member when it has none, who then takes it over, once the last write is
     * {@code interval} old.
     */
    boolean takeFieldsWrite(Long memberId, Instant now, Duration interval) {
        boolean due = lastReportedAt == null || !lastReportedAt.plus(interval).isAfter(now);

        if (!due || (reportedBy != null && !memberId.equals(reportedBy))) {
            return false;
        }

        this.reportedBy = memberId;
        this.lastReportedAt = now;

        return true;
    }
}
