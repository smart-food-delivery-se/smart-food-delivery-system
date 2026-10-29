package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentTest {

    private static final UUID PAYMENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000201");
    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-4000-8000-000000000202");
    private static final BigDecimal AMOUNT = new BigDecimal("42.50");

    @Test
    void shouldCreatePaymentWithSuppliedAmountAndPendingStatus() {
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, AMOUNT);

        assertAll(
                () -> assertEquals(0, AMOUNT.compareTo(payment.getAmount())),
                () -> assertEquals(AMOUNT.scale(), payment.getAmount().scale()),
                () -> assertEquals(PaymentStatus.PENDING, payment.getStatus()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00000000000000000001", "0.01", "1", "12.5000",
            "9999999999999999999999999999.99", "1E+100"})
    void shouldPreservePositiveAmountsWithoutRoundingOrImposingAnUnapprovedLimit(String value) {
        BigDecimal amount = new BigDecimal(value);

        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, amount);

        assertAll(
                () -> assertEquals(0, amount.compareTo(payment.getAmount())),
                () -> assertEquals(amount.scale(), payment.getAmount().scale()),
                () -> assertEquals(PaymentStatus.PENDING, payment.getStatus()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "0E+20", "-0.00000000000000000001", "-1", "-1E+100"})
    void shouldRejectZeroAndNegativeAmountsRegardlessOfScale(String value) {
        BigDecimal amount = new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> new Payment(PAYMENT_ID, ORDER_ID, amount));
    }

    @ParameterizedTest
    @MethodSource("missingRequiredInformation")
    void shouldRejectMissingRequiredInformation(UUID paymentId, UUID orderId, BigDecimal amount) {
        assertThrows(IllegalArgumentException.class, () -> new Payment(paymentId, orderId, amount));
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PAID", "FAILED"})
    void shouldAllowPendingPaymentToReachEitherTerminalStateWithoutChangingAmount(PaymentStatus terminal) {
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, AMOUNT);

        if (terminal == PaymentStatus.PAID) {
            payment.markPaid();
        } else {
            payment.markFailed();
        }

        assertAll(
                () -> assertEquals(terminal, payment.getStatus()),
                () -> assertEquals(0, AMOUNT.compareTo(payment.getAmount())),
                () -> assertEquals(AMOUNT.scale(), payment.getAmount().scale()));
    }

    @ParameterizedTest
    @MethodSource("terminalTransitions")
    void shouldRejectRepeatedAndCrossTerminalTransitionsWithoutChangingPayment(
            PaymentStatus current, PaymentStatus requested) {
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, AMOUNT);
        if (current == PaymentStatus.PAID) {
            payment.markPaid();
        } else {
            payment.markFailed();
        }

        if (requested == PaymentStatus.PAID) {
            assertThrows(IllegalStateException.class, payment::markPaid);
        } else {
            assertThrows(IllegalStateException.class, payment::markFailed);
        }

        assertAll(
                () -> assertEquals(current, payment.getStatus()),
                () -> assertEquals(0, AMOUNT.compareTo(payment.getAmount())),
                () -> assertEquals(AMOUNT.scale(), payment.getAmount().scale()));
    }

    @Test
    void shouldKeepSeparatePaymentsIndependent() {
        Payment first = new Payment(PAYMENT_ID, ORDER_ID, AMOUNT);
        Payment second = new Payment(UUID.fromString("00000000-0000-4000-8000-000000000203"),
                ORDER_ID, BigDecimal.ONE);

        first.markPaid();

        assertAll(
                () -> assertEquals(PaymentStatus.PAID, first.getStatus()),
                () -> assertEquals(PaymentStatus.PENDING, second.getStatus()),
                () -> assertEquals(0, BigDecimal.ONE.compareTo(second.getAmount())));
    }

    static Stream<Arguments> missingRequiredInformation() {
        return Stream.of(
                Arguments.of(null, ORDER_ID, AMOUNT),
                Arguments.of(PAYMENT_ID, null, AMOUNT),
                Arguments.of(PAYMENT_ID, ORDER_ID, null));
    }

    static Stream<Arguments> terminalTransitions() {
        return Stream.of(
                Arguments.of(PaymentStatus.PAID, PaymentStatus.PAID),
                Arguments.of(PaymentStatus.PAID, PaymentStatus.FAILED),
                Arguments.of(PaymentStatus.FAILED, PaymentStatus.PAID),
                Arguments.of(PaymentStatus.FAILED, PaymentStatus.FAILED));
    }
}
