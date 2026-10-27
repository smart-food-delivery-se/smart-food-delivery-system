package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockMakers;

import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class AuthenticationServiceTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("00000000-0000-4000-8000-000000000101");
    private static final UUID MANAGER_ID = UUID.fromString("00000000-0000-4000-8000-000000000102");
    private static final String EMAIL = "customer@example.test";
    private static final String PASSWORD = "T01 sample password";
    // Independent PBKDF2 fixture also used by T01, with salt bytes 0..15.
    private static final String PASSWORD_HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";

    private UserRepository users;
    private AuthenticationService service;

    @BeforeEach
    void setUp() {
        // Only the repository interface is mocked; user password verification stays real.
        users = mock(UserRepository.class, withSettings().mockMaker(MockMakers.PROXY));
        service = new AuthenticationService(users);
    }

    @Test
    void shouldAuthenticateCustomerUsingRealPasswordVerification() {
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, PASSWORD_HASH, "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer));

        User authenticated = service.login(EMAIL, PASSWORD);

        assertSame(customer, authenticated);
        verify(users).findByEmail(EMAIL);
        verifyNoMoreInteractions(users);
    }

    @Test
    void shouldAuthenticateManagerUsingRealPasswordVerification() {
        String email = "manager@example.test";
        Manager manager = new Manager(MANAGER_ID, "Sample Manager", email, PASSWORD_HASH);
        when(users.findByEmail(email)).thenReturn(Optional.of(manager));

        User authenticated = service.login(email, PASSWORD);

        assertSame(manager, authenticated);
        verify(users).findByEmail(email);
        verifyNoMoreInteractions(users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"wrong-password", "t01 sample password", " T01 sample password", "T01 sample password "})
    void shouldRejectIncorrectPasswordsWithoutTrimmingOrIgnoringCase(String candidate) {
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, PASSWORD_HASH, "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.login(EMAIL, candidate));

        assertAll(
                () -> assertFalse(failure.getMessage().contains(candidate)),
                () -> assertFalse(failure.getMessage().contains(PASSWORD_HASH)),
                () -> assertFalse(failure.getMessage().contains(EMAIL)));
        verify(users).findByEmail(EMAIL);
        verifyNoMoreInteractions(users);
    }

    @Test
    void shouldRejectStoredHashSubmittedAsPassword() {
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, PASSWORD_HASH, "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.login(EMAIL, PASSWORD_HASH));

        assertFalse(failure.getMessage().contains(PASSWORD_HASH));
    }

    @Test
    void shouldRejectNonexistentAccount() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.login(EMAIL, PASSWORD));

        assertAll(
                () -> assertFalse(failure.getMessage().contains(EMAIL)),
                () -> assertFalse(failure.getMessage().contains(PASSWORD)));
        verify(users).findByEmail(EMAIL);
        verifyNoMoreInteractions(users);
    }

    @ParameterizedTest
    @MethodSource("invalidCredentials")
    void shouldRejectNullOrBlankCredentialsBeforeRepositoryLookup(String email, String password) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.login(email, password));

        assertEquals("Invalid email or password.", failure.getMessage());
        verifyNoInteractions(users);
    }

    @Test
    void shouldUseSameFailureMessageForMissingAccountAndIncorrectPassword() {
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, PASSWORD_HASH, "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty()).thenReturn(Optional.of(customer));

        IllegalArgumentException missingAccount = assertThrows(IllegalArgumentException.class,
                () -> service.login(EMAIL, PASSWORD));
        IllegalArgumentException incorrectPassword = assertThrows(IllegalArgumentException.class,
                () -> service.login(EMAIL, "wrong-password"));

        assertEquals("Invalid email or password.", missingAccount.getMessage());
        assertEquals(missingAccount.getMessage(), incorrectPassword.getMessage());
    }

    @Test
    void shouldPropagateRepositoryFailureInsteadOfAuthenticating() {
        IllegalStateException repositoryFailure = new IllegalStateException("Repository unavailable.");
        when(users.findByEmail(EMAIL)).thenThrow(repositoryFailure);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.login(EMAIL, PASSWORD));

        assertSame(repositoryFailure, failure);
        verify(users).findByEmail(EMAIL);
        verifyNoMoreInteractions(users);
    }

    @Test
    void shouldRejectNullRepository() {
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationService(null));
    }

    @Test
    void shouldNotRetainAuthenticationBetweenLoginAttempts() {
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, PASSWORD_HASH, "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer));

        User firstLogin = service.login(EMAIL, PASSWORD);
        assertThrows(IllegalArgumentException.class, () -> service.login(EMAIL, "wrong-password"));
        User nextLogin = service.login(EMAIL, PASSWORD);

        assertSame(customer, firstLogin);
        assertSame(customer, nextLogin);
        verify(users, times(3)).findByEmail(EMAIL);
        verifyNoMoreInteractions(users);
    }

    @Test
    void shouldLookUpEmailExactlyAsSupplied() {
        String email = "  Customer@Example.test  ";
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", email, PASSWORD_HASH, "123");
        when(users.findByEmail(email)).thenReturn(Optional.of(customer));

        User authenticated = service.login(email, PASSWORD);

        assertSame(customer, authenticated);
        verify(users).findByEmail(email);
        verifyNoMoreInteractions(users);
    }

    @Test
    void shouldPreserveSignificantWhitespaceInValidPassword() {
        String password = " sample password ";
        Customer customer = new Customer(CUSTOMER_ID, "Sample Customer", EMAIL, User.hashPassword(password), "123");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer));

        User authenticated = service.login(EMAIL, password);

        assertSame(customer, authenticated);
        assertThrows(IllegalArgumentException.class, () -> service.login(EMAIL, password.strip()));
    }

    static Stream<Arguments> invalidCredentials() {
        return Stream.concat(
                Stream.of(null, "", " ", "\t\r\n", "\u2003")
                        .flatMap(value -> Stream.of(
                                Arguments.of(value, PASSWORD), Arguments.of(EMAIL, value))),
                Stream.of(Arguments.of(null, null)));
    }
}
