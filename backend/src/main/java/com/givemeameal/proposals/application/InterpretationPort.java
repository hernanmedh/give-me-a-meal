package com.givemeameal.proposals.application;

import java.util.List;

public interface InterpretationPort {
    List<Candidate> interpret(String instruction);

    record Candidate(String operation, String ingredientName, String quantity, String unit,
                     String location, String expiryDate) {}
}
