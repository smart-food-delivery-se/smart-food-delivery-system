package com.smartfooddelivery.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ResourceLock(Resources.SYSTEM_OUT)
class ConsoleNotificationSenderTest {
    private static final UUID RECIPIENT = UUID.fromString("00000000-0000-4000-8000-000000000901");

    @Test
    void shouldOutputOnlyRecipientAndSuppliedNotificationWithoutExtraPersonalData() {
        NotificationSender sender = new ConsoleNotificationSender();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream original = System.out;
        String message = "Order 123 status changed to DELIVERED.";
        try (PrintStream capture = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);

            sender.send(RECIPIENT, message);

            assertEquals("Notification to " + RECIPIENT + ": " + message + System.lineSeparator(),
                    output.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(original);
        }
    }

    @ParameterizedTest
    @MethodSource("invalidNotifications")
    void shouldRejectInvalidInputsWithoutConsoleOutput(UUID recipient, String message) {
        NotificationSender sender = new ConsoleNotificationSender();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream capture = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);

            assertThrows(IllegalArgumentException.class, () -> sender.send(recipient, message));

            assertEquals("", output.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(original);
        }
    }

    @Test
    void shouldReportConsoleIoFailureInsteadOfSilentlyAcceptingDelivery() {
        NotificationSender sender = new ConsoleNotificationSender();
        PrintStream original = System.out;
        OutputStream broken = new OutputStream() {
            @Override public void write(int value) throws IOException {
                throw new IOException("Sample output failure");
            }
        };
        try (PrintStream capture = new PrintStream(broken, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);

            assertThrows(IllegalStateException.class, () -> sender.send(RECIPIENT, "Order delivered."));
        } finally {
            System.setOut(original);
        }
    }

    static Stream<Arguments> invalidNotifications() {
        return Stream.of(Arguments.of(null, "Valid message"), Arguments.of(RECIPIENT, null),
                Arguments.of(RECIPIENT, ""), Arguments.of(RECIPIENT, " \t\n"));
    }
}
