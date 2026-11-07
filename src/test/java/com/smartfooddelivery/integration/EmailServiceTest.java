package com.smartfooddelivery.integration;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;

class EmailServiceTest {
    private static final String USERNAME = "sender@example.test";
    private static final String PASSWORD = "fake-app-password";
    private static final String RECIPIENT = "customer@example.test";

    static Stream<String> invalidAddresses() {
        return Stream.of(null, "", " ", "\t", "not-an-address", ",", "bad@", "a@example.test,b@example.test",
                "Friends:a@example.test;", "a@example.test\rBcc:bad@example.test", "a@example.test\nBcc:bad@example.test",
                "bad address@@example.test");
    }

    @Test
    void shouldAcceptValidConfigurationWithoutContactingTransport() {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertNotNull(new EmailService(USERNAME, PASSWORD));
            transport.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @MethodSource("invalidAddresses")
    void shouldRejectInvalidSenderConfigurationWithoutExposingItOrUsingTransport(String username) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new EmailService(username, PASSWORD));
            assertTrue(error.getMessage().contains("EMAIL_USERNAME"));
            assertFalse(error.getMessage().contains(PASSWORD));
            assertNull(error.getCause());
            transport.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectMissingAppPasswordWithoutUsingTransport(String password) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new EmailService(USERNAME, password));
            assertTrue(error.getMessage().contains("EMAIL_PASSWORD"));
            assertFalse(error.getMessage().contains(USERNAME));
            transport.verifyNoInteractions();
        }
    }

    @Test
    void shouldConstructUtf8PlainTextMessageAndAuthenticatedGmailSessionBeforeSingleTransportCall() throws Exception {
        EmailService service = new EmailService(USERNAME, PASSWORD);
        AtomicReference<Message> captured = new AtomicReference<>();
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            transport.when(() -> Transport.send(any(Message.class))).thenAnswer(call -> {
                captured.set(call.getArgument(0));
                return null; // Never execute Transport's real static method.
            });

            service.sendEmail(RECIPIENT, "Order — جاهز", "Hello,\nOrder status is READY.\nشكراً");

            MimeMessage message = (MimeMessage) captured.get();
            assertNotNull(message);
            assertEquals(USERNAME, ((InternetAddress) message.getFrom()[0]).getAddress());
            assertEquals(1, message.getAllRecipients().length);
            assertEquals(RECIPIENT, ((InternetAddress) message.getRecipients(Message.RecipientType.TO)[0]).getAddress());
            assertNull(message.getRecipients(Message.RecipientType.CC));
            assertNull(message.getRecipients(Message.RecipientType.BCC));
            assertEquals("Order — جاهز", message.getSubject());
            assertEquals("Hello,\nOrder status is READY.\nشكراً", message.getContent());
            message.saveChanges();
            assertTrue(message.isMimeType("text/plain"));
            assertTrue(message.getContentType().toLowerCase(java.util.Locale.ROOT).contains("utf-8"));
            Session session = message.getSession();
            assertEquals("smtp.gmail.com", session.getProperty("mail.smtp.host"));
            assertEquals("587", session.getProperty("mail.smtp.port"));
            assertEquals("true", session.getProperty("mail.smtp.auth"));
            assertEquals("true", session.getProperty("mail.smtp.starttls.enable"));
            assertEquals("true", session.getProperty("mail.smtp.starttls.required"));
            assertEquals("true", session.getProperty("mail.smtp.ssl.checkserveridentity"));
            assertEquals("TLSv1.3 TLSv1.2", session.getProperty("mail.smtp.ssl.protocols"));
            for (String key : new String[] {"connectiontimeout", "timeout", "writetimeout"}) {
                int timeout = Integer.parseInt(session.getProperty("mail.smtp." + key));
                assertTrue(timeout > 0 && timeout <= 30000, "SMTP socket operations must have bounded timeouts");
            }
            assertFalse(session.getDebug());
            assertEquals("false", session.getProperty("mail.debug.auth"));
            var authentication = session.requestPasswordAuthentication(null, 587, "smtp", "", USERNAME);
            assertEquals(USERNAME, authentication.getUserName());
            assertEquals(PASSWORD, authentication.getPassword());
            transport.verify(() -> Transport.send(message), times(1));
            transport.verifyNoMoreInteractions();
        }
    }

    @ParameterizedTest
    @MethodSource("invalidAddresses")
    void shouldRejectInvalidDestinationBeforeTransport(String destination) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            EmailService service = new EmailService(USERNAME, PASSWORD);
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.sendEmail(destination, "Subject", "Body"));
            assertTrue(error.getMessage().contains("Destination email"));
            assertFalse(error.getMessage().contains(PASSWORD));
            assertNull(error.getCause());
            transport.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "Subject\rBcc:injection", "Subject\nBcc:injection"})
    void shouldRejectBlankOrMultilineSubjectBeforeTransport(String subject) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThrows(IllegalArgumentException.class, () -> new EmailService(USERNAME, PASSWORD).sendEmail(RECIPIENT, subject, "Body"));
            transport.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\n\t"})
    void shouldRejectBlankBodyBeforeTransport(String body) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            assertThrows(IllegalArgumentException.class, () -> new EmailService(USERNAME, PASSWORD).sendEmail(RECIPIENT, "Subject", body));
            transport.verifyNoInteractions();
        }
    }

    static Stream<MessagingException> smtpFailures() {
        return Stream.of(new AuthenticationFailedException("Private SMTP detail " + PASSWORD + " " + USERNAME),
                new MessagingException("Private SMTP detail " + PASSWORD, new SocketTimeoutException("Connection timed out")),
                new SendFailedException("Private recipient detail " + RECIPIENT + " " + PASSWORD));
    }

    @ParameterizedTest
    @MethodSource("smtpFailures")
    void shouldPropagateSanitizedTransportFailureWithoutRetriesOrCredentialExposure(MessagingException failure) {
        try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            transport.when(() -> Transport.send(any(Message.class))).thenThrow(failure);

            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> new EmailService(USERNAME, PASSWORD).sendEmail(RECIPIENT, "Subject", "Body"));

            assertTrue(error.getMessage().contains(failure instanceof AuthenticationFailedException ? "authentication failed" : "SMTP delivery failed"));
            assertNull(error.getCause());
            StringWriter diagnostic = new StringWriter();
            error.printStackTrace(new PrintWriter(diagnostic));
            assertFalse(diagnostic.toString().contains(PASSWORD));
            assertFalse(diagnostic.toString().contains(USERNAME));
            assertFalse(diagnostic.toString().contains(RECIPIENT));
            assertFalse(diagnostic.toString().contains("Private SMTP detail"));
            transport.verify(() -> Transport.send(any(Message.class)), times(1));
            transport.verifyNoMoreInteractions();
        }
    }
}
