package com.smartfooddelivery.domain.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DriverStatusTest {
    @Test
    void shouldExposeOnlyApprovedStatuses() {
        assertArrayEquals(new DriverStatus[]{DriverStatus.AVAILABLE, DriverStatus.BUSY}, DriverStatus.values());
        assertEquals(DriverStatus.AVAILABLE, DriverStatus.valueOf("AVAILABLE"));
        assertEquals(DriverStatus.BUSY, DriverStatus.valueOf("BUSY"));
    }
}
