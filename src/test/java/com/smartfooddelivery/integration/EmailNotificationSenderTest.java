package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;
import java.util.UUID;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class EmailNotificationSenderTest {
    private static final UUID ID = new UUID(0, 2601), OTHER = new UUID(0, 2602);
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private UserRepository users;
    private EmailService email;
    private NotificationSender sender;

    @BeforeEach
    void setUp() {
        users = mockPort(UserRepository.class);
        email = mock(EmailService.class);
        sender = new EmailNotificationSender(users, email);
    }

    @Test
    void shouldResolveRegisteredCustomerAndDelegateOneMeaningfulMessageThroughNotificationInterface() {
        when(users.findById(ID)).thenReturn(Optional.of(customer(ID)));
        String event = "Order " + OTHER + " status changed from CONFIRMED to PREPARING.";

        sender.send(ID, event);

        verify(users).findById(ID);
        verify(email).sendEmail("customer@example.test", "Smart Food Delivery — Order Update",
                "Hello,\n\n" + event + "\n\nThank you for using Smart Food Delivery!");
        verifyNoMoreInteractions(users, email);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "manager", "mismatched"})
    void shouldRejectUnresolvableOrUnrelatedAccountsWithoutSending(String kind) {
        switch (kind) {
            case "missing" -> when(users.findById(ID)).thenReturn(Optional.empty());
            case "manager" -> when(users.findById(ID)).thenReturn(Optional.of(new Manager(ID, "Manager", "manager@example.test", HASH)));
            case "mismatched" -> when(users.findById(ID)).thenReturn(Optional.of(customer(OTHER)));
            default -> throw new AssertionError(kind);
        }
        assertThrows(IllegalStateException.class, () -> sender.send(ID, "Order updated"));
        verifyNoInteractions(email);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectBlankMessageBeforeLookup(String message) {
        assertThrows(IllegalArgumentException.class, () -> sender.send(ID, message));
        verifyNoInteractions(users, email);
    }

    @Test
    void shouldRejectNullRecipientAndDependencies() {
        assertThrows(IllegalArgumentException.class, () -> sender.send(null, "Message"));
        assertThrows(IllegalArgumentException.class, () -> new EmailNotificationSender(null, email));
        assertThrows(IllegalArgumentException.class, () -> new EmailNotificationSender(users, null));
        verifyNoInteractions(users, email);
    }

    @Test
    void shouldPropagateDeliveryFailureForPublisherIsolationWithoutRetrying() {
        when(users.findById(ID)).thenReturn(Optional.of(customer(ID)));
        IllegalStateException failure = new IllegalStateException("Sanitized SMTP failure");
        doThrow(failure).when(email).sendEmail(eq("customer@example.test"), anyString(), anyString());

        assertSame(failure, assertThrows(IllegalStateException.class, () -> sender.send(ID, "Order updated")));

        verify(email).sendEmail(eq("customer@example.test"), anyString(), anyString());
        verifyNoMoreInteractions(email);
    }

    private static Customer customer(UUID id) { return new Customer(id, "Customer", "customer@example.test", HASH, "123"); }
}
