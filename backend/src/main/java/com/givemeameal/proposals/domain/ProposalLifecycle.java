package com.givemeameal.proposals.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record ProposalLifecycle(State state, long revision, Instant createdAt, Instant updatedAt, Instant expiresAt) {
    private static final Duration RETENTION = Duration.ofDays(30);

    public ProposalLifecycle {
        Objects.requireNonNull(state);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(updatedAt);
        if (revision < 1 || updatedAt.isBefore(createdAt) || (state == State.PENDING || state == State.EXPIRED) != (expiresAt != null)) {
            throw new IllegalArgumentException("Invalid proposal lifecycle");
        }
    }

    public static ProposalLifecycle create(Instant now) {
        return new ProposalLifecycle(State.PENDING, 1, now, now, now.plus(RETENTION));
    }

    public State effectiveState(Instant now) {
        return state == State.PENDING && !now.isBefore(expiresAt) ? State.EXPIRED : state;
    }

    public ProposalLifecycle edit(long expectedRevision, Instant now) {
        requirePending(expectedRevision, now);
        return new ProposalLifecycle(State.PENDING, revision + 1, createdAt, now, now.plus(RETENTION));
    }

    public ProposalLifecycle cancel(long expectedRevision, Instant now) {
        requirePending(expectedRevision, now);
        return new ProposalLifecycle(State.CANCELLED, revision + 1, createdAt, now, null);
    }

    public ProposalLifecycle confirm(long expectedRevision, Instant now) {
        if (state == State.CONFIRMED) {
            requireRevision(expectedRevision);
            return this;
        }
        requirePending(expectedRevision, now);
        return new ProposalLifecycle(State.CONFIRMED, revision, createdAt, now, null);
    }

    public ProposalLifecycle expire(Instant now) {
        if (state != State.PENDING || effectiveState(now) != State.EXPIRED) {
            return this;
        }
        return new ProposalLifecycle(State.EXPIRED, revision, createdAt, now, expiresAt);
    }

    public boolean canPurgeDraft(Instant now) {
        return effectiveState(now) == State.EXPIRED
                || (state == State.CANCELLED && !now.isBefore(updatedAt.plus(RETENTION)));
    }

    private void requirePending(long expectedRevision, Instant now) {
        State effective = effectiveState(now);
        if (effective == State.EXPIRED) {
            throw new Rejected("PROPOSAL_EXPIRED");
        }
        if (effective != State.PENDING) {
            throw new Rejected("INVALID_PROPOSAL_STATE");
        }
        requireRevision(expectedRevision);
    }

    private void requireRevision(long expectedRevision) {
        if (revision != expectedRevision) {
            throw new Rejected("STALE_REVISION");
        }
    }

    public enum State { PENDING, CANCELLED, CONFIRMED, EXPIRED }

    public static final class Rejected extends RuntimeException {
        public Rejected(String code) {
            super(code);
        }
    }
}
