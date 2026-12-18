package com.givemeameal.pantry.adapter.web;

import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class CommandFingerprintTest {
    private final JsonMapper json = new JsonMapper();

    @Test
    void ignoresObjectOrderAndEquivalentDecimalQuantitySpellings() {
        assertThat(fingerprint("""
                {"quantity":"1.0000","revision":2,"location":null}
                """)).isEqualTo(fingerprint("""
                {"revision":2,"location":null,"quantity":"1"}
                """));
    }

    @Test
    void preservesNullAndOmittedFieldsAndProposalReviewOrder() {
        assertThat(fingerprint("{\"location\":null}")).isNotEqualTo(fingerprint("{}"));
        assertThat(fingerprint("{\"items\":[{\"quantity\":\"1\"},{\"quantity\":\"2\"}]}"))
                .isNotEqualTo(fingerprint("{\"items\":[{\"quantity\":\"2\"},{\"quantity\":\"1\"}]}"));
    }

    @Test
    void includesMethodRouteAndRevision() {
        var body = json.readTree("{\"revision\":1}");
        var first = CommandFingerprint.hash("PATCH", "/stock/a", body);
        assertThat(first).isNotEqualTo(CommandFingerprint.hash("PUT", "/stock/a", body));
        assertThat(first).isNotEqualTo(CommandFingerprint.hash("PATCH", "/stock/b", body));
        assertThat(first).isNotEqualTo(fingerprint("{\"revision\":2}"));
    }

    @Test
    void keyedInstructionFingerprintsAreDeterministicAndKeyDependent() {
        var firstKey = new SecretKeySpec(new byte[32], "HmacSHA256");
        byte[] other = new byte[32];
        other[0] = 1;
        var secondKey = new SecretKeySpec(other, "HmacSHA256");
        var body = json.readTree("{\"instruction\":\"add chicken\"}");
        byte[] first = CommandFingerprint.keyedHash(firstKey, "POST", "/proposals", body);
        assertThat(first).isEqualTo(CommandFingerprint.keyedHash(firstKey, "POST", "/proposals", body));
        assertThat(first).isNotEqualTo(CommandFingerprint.keyedHash(secondKey, "POST", "/proposals", body));
    }

    private byte[] fingerprint(String body) {
        return CommandFingerprint.hash("PATCH", "/stock/a", json.readTree(body));
    }
}
