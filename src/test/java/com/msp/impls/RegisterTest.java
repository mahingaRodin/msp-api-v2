package com.msp.impls;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class RegisterTest {
    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.01", "9007199254740992", "99999999999999999999"})
    void rejectsInvalidCounts(String value) {
        assertThrows(ResponseStatusException.class, () -> Register.rwf(new BigDecimal(value)));
    }

    @Test void requiresCount() {
        assertThrows(ResponseStatusException.class, () -> Register.rwf(null));
    }

    @Test void acceptsWholeRwf() {
        assertEquals(0, Register.rwf(BigDecimal.ZERO));
        assertEquals(82000, Register.rwf(new BigDecimal("82000.00")));
    }
}
