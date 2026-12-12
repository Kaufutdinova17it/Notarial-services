package com.example.notary.service;

import com.example.notary.model.Client;
import com.example.notary.repository.ClientRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit-тесты ClientService")
class ClientServiceTest {

    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private ClientService clientService;

    @Test
    @DisplayName("Успешная регистрация нормализует e-mail и хеширует пароль")
    void registerClient_WithValidData_ShouldReturnSavedClient() {
        givenSuccessfulRegistration();

        Client result = clientService.registerClient(
                "Иванов Иван", "4510 123456", "+7 900 111-22-33",
                "IVAN@EXAMPLE.COM", "secret123");

        assertEquals(1L, result.getId());
        assertEquals("ivan@example.com", result.getEmail());
        assertNotEquals("secret123", result.getAuthData());
    }

    @Test
    @DisplayName("Пароль из шести символов принимается")
    void registerClient_WithSixCharacterPassword_ShouldAcceptBoundaryValue() {
        givenSuccessfulRegistration();

        Client result = clientService.registerClient(
                "Иванов Иван", "4510 123456", "", "ivan@example.com", "123456");

        assertEquals(1L, result.getId());
    }

    @Test
    @DisplayName("Пароль из пяти символов отклоняется")
    void registerClient_WithFiveCharacterPassword_ShouldThrowException() {
        when(clientRepository.findByEmail("ivan@example.com")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> clientService.registerClient(
                "Иванов Иван", "4510 123456", "", "ivan@example.com", "12345"));

        verify(clientRepository, never()).save(any(Client.class));
    }

    @Test
    @DisplayName("Пустое ФИО отклоняется до обращения к репозиторию")
    void registerClient_WithBlankFullName_ShouldThrowException() {
        assertThrows(IllegalArgumentException.class, () -> clientService.registerClient(
                " ", "4510 123456", "", "ivan@example.com", "secret123"));

        verifyNoInteractions(clientRepository);
    }

    @Test
    @DisplayName("Повторный e-mail не сохраняется")
    void registerClient_WithExistingEmail_ShouldThrowException() {
        when(clientRepository.findByEmail("ivan@example.com"))
                .thenReturn(Optional.of(existingClient("ignored")));

        assertThrows(IllegalArgumentException.class, () -> clientService.registerClient(
                "Иванов Иван", "4510 123456", "", "IVAN@EXAMPLE.COM", "secret123"));

        verify(clientRepository, never()).save(any(Client.class));
    }

    @Test
    @DisplayName("Вход с правильным паролем возвращает клиента")
    void login_WithCorrectPassword_ShouldReturnClient() {
        Client client = existingClient("secret123");
        when(clientRepository.findByEmail("ivan@example.com")).thenReturn(Optional.of(client));

        Client result = clientService.login("ivan@example.com", "secret123");

        assertSame(client, result);
    }

    @Test
    @DisplayName("Вход с неправильным паролем вызывает исключение")
    void login_WithWrongPassword_ShouldThrowException() {
        when(clientRepository.findByEmail("ivan@example.com"))
                .thenReturn(Optional.of(existingClient("secret123")));

        assertThrows(IllegalArgumentException.class,
                () -> clientService.login("ivan@example.com", "wrong-password"));
    }

    @Test
    @DisplayName("Пустой результат поиска клиента вызывает исключение")
    void findById_WithMissingClient_ShouldThrowException() {
        when(clientRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> clientService.findById(99L));
    }

    private void givenSuccessfulRegistration() {
        when(clientRepository.findByEmail("ivan@example.com")).thenReturn(Optional.empty());
        when(clientRepository.save(any(Client.class))).thenAnswer(invocation -> {
            Client client = invocation.getArgument(0);
            client.setId(1L);
            return client;
        });
    }

    private Client existingClient(String password) {
        return new Client(1L, "Иванов Иван", "4510 123456", "",
                "ivan@example.com", Passwords.hash(password));
    }
}
