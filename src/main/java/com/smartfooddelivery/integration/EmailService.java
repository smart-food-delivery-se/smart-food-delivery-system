package com.smartfooddelivery.integration;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/** Sends plain-text Gmail email using the instructor's Jakarta Mail SMTP approach. */
public class EmailService {
    /** SMTP account, validated before any send is possible. */
    private final String username;

    /** Gmail App Password, held only in this integration adapter. */
    private final String password;

    /** Finite socket connection, read, and write timeouts in milliseconds. */
    private static final String SMTP_TIMEOUT_MS = "10000";

    /**
     * Configures the Gmail SMTP account without contacting a server.
     *
     * @param username single valid sender email address
     * @param password Gmail App Password, never the regular account password
     * @throws IllegalArgumentException if either setting is missing or invalid
     */
    public EmailService(String username, String password) {
        validateAddress(username, "EMAIL_USERNAME");
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("EMAIL_PASSWORD must contain a Gmail App Password.");
        }
        this.username = username;
        this.password = password;
    }

    /**
     * Sends one UTF-8 plain-text message to one validated recipient.
     * SMTP failures are sanitized before propagating to the notification publisher.
     * No retries are attempted.
     *
     * @param to single destination email address
     * @param subject nonblank single-line subject
     * @param body nonblank plain-text message
     * @throws IllegalArgumentException if message inputs are invalid
     * @throws IllegalStateException if SMTP delivery fails
     */
    public void sendEmail(String to, String subject, String body) {
        validateAddress(to, "Destination email");
        if (subject == null || subject.isBlank() || subject.contains("\r") || subject.contains("\n")) {
            throw new IllegalArgumentException("Email subject must be a nonblank single line.");
        }
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("Email body must not be blank.");
        }

        Properties props = new Properties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.host", "smtp.gmail.com");
        props.put("mail.smtp.port", "587");
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.3 TLSv1.2");
        props.put("mail.smtp.connectiontimeout", SMTP_TIMEOUT_MS);
        props.put("mail.smtp.timeout", SMTP_TIMEOUT_MS);
        props.put("mail.smtp.writetimeout", SMTP_TIMEOUT_MS);
        props.put("mail.debug", "false");
        props.put("mail.debug.auth", "false");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });
        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(username));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, true));
            message.setSubject(subject, StandardCharsets.UTF_8.name());
            message.setText(body, StandardCharsets.UTF_8.name());
            Transport.send(message);
        } catch (MessagingException exception) {
            // SMTP exceptions can contain addresses and authentication/server details.
            // Do not attach the original exception: OrderEventPublisher logs failures.
            String failure = exception instanceof AuthenticationFailedException
                    ? "Gmail authentication failed. Verify EMAIL_USERNAME and the Gmail App Password."
                    : "Gmail SMTP delivery failed. Check connectivity and STARTTLS configuration.";
            throw new IllegalStateException(failure);
        }
    }

    /** Rejects recipient lists, groups, missing domains, and header injection without echoing input. */
    private static void validateAddress(String value, String label) {
        if (value == null || value.isBlank() || value.contains("\r") || value.contains("\n")) {
            throw new IllegalArgumentException(label + " must be one valid email address.");
        }
        try {
            InternetAddress[] addresses = InternetAddress.parse(value, true);
            if (addresses.length != 1 || addresses[0].isGroup() || !addresses[0].getAddress().contains("@")) {
                throw new IllegalArgumentException(label + " must be one valid email address.");
            }
            addresses[0].validate();
        } catch (AddressException exception) {
            throw new IllegalArgumentException(label + " must be one valid email address.");
        }
    }
}
