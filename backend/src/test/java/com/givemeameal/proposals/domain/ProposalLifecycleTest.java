package com.givemeameal.proposals.domain;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProposalLifecycleTest {
    private static final Instant NOW = Instant.parse("2026-11-23T00:00:00Z");
    private static final Duration WINDOW = Duration.ofDays(30);

    @Test
    void successfulEditRenewsTheDeadlineAndInvalidatesTheOldRevision() {
        var draft = ProposalLifecycle.create(NOW);
        Instant editedAt = NOW.plus(Duration.ofDays(5));
        var edited = draft.edit(1, editedAt);
        assertThat(edited.expiresAt()).isEqualTo(editedAt.plus(WINDOW));
        assertThatThrownBy(() -> edited.confirm(1, editedAt))
                .isInstanceOf(ProposalLifecycle.Rejected.class).hasMessage("STALE_REVISION");
    }

    @Test
    void expiresAtTheExactDeadlineAndPreservesItWhenDraftContentsArePurged() {
        var draft = ProposalLifecycle.create(NOW);
        Instant deadline = NOW.plus(WINDOW);
        assertThat(draft.effectiveState(deadline.minusNanos(1))).isEqualTo(ProposalLifecycle.State.PENDING);
        assertThatThrownBy(() -> draft.confirm(1, deadline))
                .isInstanceOf(ProposalLifecycle.Rejected.class).hasMessage("PROPOSAL_EXPIRED");
        var tombstone = draft.expire(deadline);
        assertThat(tombstone.state()).isEqualTo(ProposalLifecycle.State.EXPIRED);
        assertThat(tombstone.expiresAt()).isEqualTo(deadline);
    }

    @Test
    void cancelledDraftRetentionStartsAtCancellation() {
        Instant cancelledAt = NOW.plus(Duration.ofDays(2));
        var cancelled = ProposalLifecycle.create(NOW).cancel(1, cancelledAt);
        assertThat(cancelled.canPurgeDraft(cancelledAt.plus(WINDOW).minusNanos(1))).isFalse();
        assertThat(cancelled.canPurgeDraft(cancelledAt.plus(WINDOW))).isTrue();
    }

    @Test
    void confirmedRevisionReplaysWithoutChangingTheLifecycle() {
        var confirmed = ProposalLifecycle.create(NOW).confirm(1, NOW);
        assertThat(confirmed.confirm(1, NOW.plus(WINDOW))).isSameAs(confirmed);
        assertThatThrownBy(() -> confirmed.confirm(2, NOW))
                .isInstanceOf(ProposalLifecycle.Rejected.class).hasMessage("STALE_REVISION");
    }
}
