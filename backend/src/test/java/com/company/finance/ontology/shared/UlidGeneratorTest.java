package com.company.finance.ontology.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UlidGeneratorTest {
    @Test
    void generatesApiCompatibleIds() {
        var generator = new UlidGenerator(Clock.fixed(Instant.parse("2026-08-14T00:00:00Z"), ZoneOffset.UTC));

        String id = generator.next();

        assertThat(id).hasSize(26).matches("^[0-9A-HJKMNP-TV-Z]{26}$");
    }
}
