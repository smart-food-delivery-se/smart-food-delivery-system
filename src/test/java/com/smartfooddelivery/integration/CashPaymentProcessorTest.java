package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.Payment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CashPaymentProcessorTest {

    private static final UUID PAYMENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000301");
    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-4000-8000-000000000302");

    @ParameterizedTest
    @ValueSource(strings = {"0.00000000000000000001", "0.01", "1", "12.5000",
            "9999999999999999999999999999.99", "1E+100"})
    void shouldAcceptValidPendingPaymentWithoutConfirmingCollectionOrChangingAmount(String value) {
        BigDecimal amount = new BigDecimal(value);
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, amount);
        PaymentProcessor processor = new CashPaymentProcessor();

        boolean accepted = processor.process(payment);

        assertAll(
                () -> assertTrue(accepted),
                () -> assertEquals(PaymentStatus.PENDING, payment.getStatus()),
                () -> assertEquals(0, amount.compareTo(payment.getAmount())),
                () -> assertEquals(amount.scale(), payment.getAmount().scale()));
    }

    @Test
    void shouldRejectNullPaymentAndRemainUsableForAValidRequest() {
        CashPaymentProcessor processor = new CashPaymentProcessor();
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, BigDecimal.ONE);

        assertThrows(IllegalArgumentException.class, () -> processor.process(null));

        assertTrue(processor.process(payment));
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PAID", "FAILED"})
    void shouldRejectTerminalPaymentsWithoutChangingTheirStatusOrAmount(PaymentStatus terminal) {
        BigDecimal amount = new BigDecimal("42.50");
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, amount);
        CashPaymentProcessor processor = new CashPaymentProcessor();
        if (terminal == PaymentStatus.PAID) {
            payment.markPaid();
        } else {
            payment.markFailed();
        }

        boolean accepted = processor.process(payment);

        assertAll(
                () -> assertFalse(accepted),
                () -> assertEquals(terminal, payment.getStatus()),
                () -> assertEquals(0, amount.compareTo(payment.getAmount())),
                () -> assertEquals(amount.scale(), payment.getAmount().scale()));
    }

    @Test
    void shouldLeaveDuplicatePendingRequestDetectionToTheFuturePaymentService() {
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, BigDecimal.ONE);
        CashPaymentProcessor processor = new CashPaymentProcessor();

        boolean firstAcceptance = processor.process(payment);
        boolean repeatedAcceptance = processor.process(payment);

        assertAll(
                () -> assertTrue(firstAcceptance),
                () -> assertTrue(repeatedAcceptance),
                () -> assertEquals(PaymentStatus.PENDING, payment.getStatus()));
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PAID", "FAILED"})
    void shouldRejectPreviouslyAcceptedPaymentAfterExplicitCompletion(PaymentStatus terminal) {
        Payment payment = new Payment(PAYMENT_ID, ORDER_ID, BigDecimal.ONE);
        CashPaymentProcessor processor = new CashPaymentProcessor();
        assertTrue(processor.process(payment));
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        if (terminal == PaymentStatus.PAID) {
            payment.markPaid();
        } else {
            payment.markFailed();
        }

        boolean acceptedAgain = processor.process(payment);

        assertFalse(acceptedAgain);
        assertEquals(terminal, payment.getStatus());
    }
}
