package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.integration.PaymentProcessor;
import com.smartfooddelivery.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.util.NoSuchElementException;
import java.util.Optional;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.ORDER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.OTHER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.assertMoney;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.order;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PaymentServiceTest {
    private OrderRepository orders;
    private PaymentProcessor processor;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        orders = mockPort(OrderRepository.class);
        processor = mockPort(PaymentProcessor.class);
        service = new PaymentService(orders, processor);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldProcessPendingRequestThenAttachAndPersistCorrectResult(boolean accepted) {
        Order order = pricedOrder("42.5000");
        PriceBreakdown price = order.getPriceBreakdown().orElseThrow();
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(processor.process(any(Payment.class))).thenAnswer(call -> {
            Payment request = call.getArgument(0);
            assertEquals(PaymentStatus.PENDING, request.getStatus());
            assertMoney("42.50", request.getAmount());
            assertTrue(order.getPayment().isEmpty(), "No payment should be attached before processing finishes");
            return accepted;
        });

        Payment result = service.processCash(ORDER_ID);

        assertSame(result, order.getPayment().orElseThrow());
        assertSame(price, order.getPriceBreakdown().orElseThrow());
        assertEquals(accepted ? PaymentStatus.PENDING : PaymentStatus.FAILED, result.getStatus());
        assertMoney("42.50", result.getAmount());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        InOrder calls = inOrder(orders, processor);
        calls.verify(orders).findById(ORDER_ID);
        calls.verify(processor).process(result);
        calls.verify(orders).save(order);
        verifyNoMoreInteractions(orders, processor);
    }

    @Test
    void shouldRejectNullIdBeforeRepositoryOrProcessorAccess() {
        assertThrows(IllegalArgumentException.class, () -> service.processCash(null));
        verifyNoInteractions(orders, processor);
    }

    @Test
    void shouldRejectMissingOrderWithoutProcessingOrSaving() {
        when(orders.findById(ORDER_ID)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> service.processCash(ORDER_ID));

        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @Test
    void shouldRejectRepositoryReturningDifferentOrder() {
        when(orders.findById(OTHER_ID)).thenReturn(Optional.of(pricedOrder("10")));

        assertThrows(IllegalStateException.class, () -> service.processCash(OTHER_ID));
        verify(orders).findById(OTHER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @Test
    void shouldRejectMissingPricingWithoutAttachingPayment() {
        Order order = order();
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertTrue(order.getPayment().isEmpty());
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0000", "0.005", "0.00001"})
    void shouldRejectZeroOrUnfinalizedTotalsWithoutRoundingThemIntoPaymentAmounts(String total) {
        Order order = pricedOrder(total);
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertTrue(order.getPayment().isEmpty());
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @ParameterizedTest
    @EnumSource(PaymentStatus.class)
    void shouldRejectExistingPaymentInEveryStatusWithoutReplacingIt(PaymentStatus status) {
        Order order = pricedOrder("10");
        Payment existing = new Payment(OTHER_ID, ORDER_ID, BigDecimal.TEN);
        if (status == PaymentStatus.PAID) {
            existing.markPaid();
        } else if (status == PaymentStatus.FAILED) {
            existing.markFailed();
        }
        order.attachPayment(existing);
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertSame(existing, order.getPayment().orElseThrow());
        assertEquals(status, existing.getStatus());
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRejectRepeatedServiceRequestAfterEitherAcceptedOrFailedPayment(boolean accepted) {
        Order order = pricedOrder("10");
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(processor.process(any(Payment.class))).thenReturn(accepted);
        Payment first = service.processCash(ORDER_ID);

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertSame(first, order.getPayment().orElseThrow());
        verify(processor).process(first);
        verify(orders).save(order);
        verifyNoMoreInteractions(processor);
    }

    @Test
    void shouldPropagateProcessorExceptionWithoutAttachmentOrPersistence() {
        Order order = pricedOrder("10");
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        IllegalStateException failure = new IllegalStateException("Sample processor rejection");
        when(processor.process(any(Payment.class))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID)));

        assertTrue(order.getPayment().isEmpty());
        verify(orders).findById(ORDER_ID);
        verify(processor).process(any(Payment.class));
        verifyNoMoreInteractions(orders, processor);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"PAID", "FAILED"})
    void shouldRejectProcessorChangingPaymentStatusWithoutAttachingIt(PaymentStatus unexpected) {
        Order order = pricedOrder("10");
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(processor.process(any(Payment.class))).thenAnswer(call -> {
            Payment request = call.getArgument(0);
            if (unexpected == PaymentStatus.PAID) {
                request.markPaid();
            } else {
                request.markFailed();
            }
            return true;
        });

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertTrue(order.getPayment().isEmpty());
        verify(orders, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectDeliveredOrderWithoutCallingProcessorOrChangingPricing() {
        Order order = pricedOrder("10");
        PriceBreakdown existing = order.getPriceBreakdown().orElseThrow();
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY);
        order.assignDriver(OTHER_ID);
        order.transitionTo(OrderStatus.OUT_FOR_DELIVERY);
        order.transitionTo(OrderStatus.DELIVERED);
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID));

        assertTrue(order.getPayment().isEmpty());
        assertSame(existing, order.getPriceBreakdown().orElseThrow());
        assertThrows(IllegalStateException.class, () -> order.setPriceBreakdown(existing));
        assertThrows(IllegalStateException.class,
                () -> order.attachPayment(new Payment(OTHER_ID, ORDER_ID, BigDecimal.TEN)));
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(processor);
    }

    @Test
    void shouldEnforceOrderOwnershipAndLockPricingOncePaymentIsAttached() {
        Order order = pricedOrder("10");
        Payment wrongOwner = new Payment(ORDER_ID, OTHER_ID, BigDecimal.TEN);
        PriceBreakdown initial = order.getPriceBreakdown().orElseThrow();

        assertThrows(IllegalArgumentException.class, () -> order.attachPayment(wrongOwner));
        assertThrows(IllegalArgumentException.class, () -> order.attachPayment(null));
        assertThrows(IllegalArgumentException.class, () -> order.setPriceBreakdown(null));
        assertTrue(order.getPayment().isEmpty());
        Payment correct = new Payment(OTHER_ID, ORDER_ID, BigDecimal.TEN);
        order.attachPayment(correct);

        assertThrows(IllegalStateException.class, () -> order.attachPayment(correct));
        assertThrows(IllegalStateException.class, () -> order.setPriceBreakdown(initial));
        assertSame(correct, order.getPayment().orElseThrow());
        assertSame(initial, order.getPriceBreakdown().orElseThrow());
    }

    @Test
    void shouldPropagatePersistenceFailureWithoutPretendingPaymentWasCollected() {
        Order order = pricedOrder("10");
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(processor.process(any(Payment.class))).thenReturn(true);
        IllegalStateException failure = new IllegalStateException("Sample persistence failure");
        org.mockito.Mockito.doThrow(failure).when(orders).save(order);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.processCash(ORDER_ID)));

        assertEquals(PaymentStatus.PENDING, order.getPayment().orElseThrow().getStatus());
        verify(orders).save(order);
    }

    @Test
    void shouldRejectMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(null, processor));
        assertThrows(IllegalArgumentException.class, () -> new PaymentService(orders, null));
    }

    private static Order pricedOrder(String total) {
        Order order = order();
        order.setPriceBreakdown(new PriceBreakdown(new BigDecimal(total), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        return order;
    }
}
