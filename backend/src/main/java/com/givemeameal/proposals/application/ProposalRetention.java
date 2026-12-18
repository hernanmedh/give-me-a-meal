package com.givemeameal.proposals.application;

import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.application.PantryCommandStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ProposalRetention {
    private final Store cleanup;
    private final ProposalStore proposals;
    private final PantryCommandStore commands;
    private final Clock clock;

    public ProposalRetention(Store cleanup, ProposalStore proposals, PantryCommandStore commands, Clock clock) {
        this.cleanup = cleanup;
        this.proposals = proposals;
        this.commands = commands;
        this.clock = clock;
    }

    public void runBatch() {
        for (Candidate candidate : cleanup.cleanupCandidates(clock.instant(), 50)) {
            commands.inLockedTransaction(candidate.pantry(), () -> {
                var now = clock.instant();
                proposals.find(candidate.pantry().pantryId(), candidate.proposalId()).ifPresent(proposal -> {
                    var state = proposal.lifecycle();
                    if (state.canPurgeDraft(now) && !proposal.items().isEmpty()) {
                        UUID pantryId = candidate.pantry().pantryId();
                        proposals.updateLifecycle(pantryId, proposal.id(), state.expire(now), null);
                        proposals.removeDraftItems(pantryId, proposal.id());
                        cleanup.scrubDraftReceipts(pantryId, proposal.id());
                    }
                });
                return null;
            });
        }
    }

    public interface Store {
        List<Candidate> cleanupCandidates(Instant now, int limit);
        void scrubDraftReceipts(UUID pantryId, UUID proposalId);
    }

    public record Candidate(OwnedPantry pantry, UUID proposalId) {}
}
