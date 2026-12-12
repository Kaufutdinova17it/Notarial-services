package com.example.notary.service;

import com.example.notary.model.Application;
import com.example.notary.model.ApplicationStatus;
import com.example.notary.model.Payment;
import com.example.notary.model.PaymentStatus;
import com.example.notary.model.PricingType;
import com.example.notary.model.Service;
import com.example.notary.patterns.behavioral.strategy.PricingContext;
import com.example.notary.patterns.structural.adapter.PaymentGateway;
import com.example.notary.patterns.structural.adapter.PaymentResult;
import com.example.notary.payment.ApplicationCatalogClient;
import com.example.notary.repository.PaymentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit-тесты PaymentService")
class PaymentServiceTest {

    private static final long APPLICATION_ID = 7L;
    private static final long SERVICE_ID = 11L;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ApplicationCatalogClient applicationCatalogClient;

    @Mock
    private PaymentGateway paymentGateway;

    @InjectMocks
    private PaymentService paymentService;

    @Test
    @DisplayName("Оплата фиксированного тарифа сохраняет успешный платёж")
    void payForApplication_WithFixedPrice_ShouldSavePaidPayment() {
        givenApplicationAndService(service(PricingType.FIXED, "1500.00"));
        givenSuccessfulGateway("1500.00");
        givenPaymentWillBeSaved();

        Payment result = paymentService.payForApplication(APPLICATION_ID, PricingContext.EMPTY);

        assertEquals(new BigDecimal("1500.00"), result.getAmount());
        assertEquals(PaymentStatus.PAID, result.getStatus());
        verify(paymentGateway).pay(APPLICATION_ID, new BigDecimal("1500.00"));
    }

    @Test
    @DisplayName("Процентный тариф рассчитывается от суммы сделки")
    void payForApplication_WithDealAmount_ShouldCalculatePercentagePrice() {
        givenApplicationAndService(service(PricingType.PERCENTAGE, "0.00"));
        givenSuccessfulGateway("25000.00");
        givenPaymentWillBeSaved();

        Payment result = paymentService.payForApplication(APPLICATION_ID,
                PricingContext.ofDealAmount(new BigDecimal("5000000.00")));

        assertEquals(new BigDecimal("25000.00"), result.getAmount());
        assertEquals(PaymentStatus.PAID, result.getStatus());
    }

    @Test
    @DisplayName("Нулевой тариф принимается как граничное значение")
    void payForApplication_WithZeroPrice_ShouldAcceptBoundaryValue() {
        givenApplicationAndService(service(PricingType.FIXED, "0.00"));
        givenSuccessfulGateway("0.00");
        givenPaymentWillBeSaved();

        Payment result = paymentService.payForApplication(APPLICATION_ID, PricingContext.EMPTY);

        assertEquals(new BigDecimal("0.00"), result.getAmount());
        assertEquals(PaymentStatus.PAID, result.getStatus());
    }

    @Test
    @DisplayName("Отсутствующая заявка не вызывает платёжный шлюз")
    void payForApplication_WithMissingApplication_ShouldThrowException() {
        when(applicationCatalogClient.findApplication(APPLICATION_ID))
                .thenThrow(new IllegalArgumentException("Заявка не найдена"));

        assertThrows(IllegalArgumentException.class,
                () -> paymentService.payForApplication(APPLICATION_ID, PricingContext.EMPTY));

        verifyNoInteractions(paymentGateway, paymentRepository);
    }

    @Test
    @DisplayName("Пустая сумма сделки для процентного тарифа отклоняется")
    void payForApplication_WithoutDealAmount_ShouldThrowException() {
        givenApplicationAndService(service(PricingType.PERCENTAGE, "0.00"));

        assertThrows(IllegalArgumentException.class,
                () -> paymentService.payForApplication(APPLICATION_ID, PricingContext.EMPTY));

        verify(paymentGateway, never()).pay(anyLong(), any());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ошибка шлюза сохраняет неуспешный платёж и вызывает исключение")
    void payForApplication_WithFailedGateway_ShouldSaveFailedPaymentAndThrowException() {
        givenApplicationAndService(service(PricingType.FIXED, "1500.00"));
        when(paymentGateway.pay(APPLICATION_ID, new BigDecimal("1500.00")))
                .thenReturn(PaymentResult.failure("Отказ банка"));
        givenPaymentWillBeSaved();

        assertThrows(IllegalStateException.class,
                () -> paymentService.payForApplication(APPLICATION_ID, PricingContext.EMPTY));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(PaymentStatus.FAILED, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("Пустой результат поиска платежа вызывает исключение")
    void findById_WithMissingPayment_ShouldThrowException() {
        when(paymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> paymentService.findById(99L));
    }

    private void givenApplicationAndService(Service service) {
        Application application = new Application(APPLICATION_ID, 3L, SERVICE_ID,
                ApplicationStatus.CREATED, "Тестовая заявка", LocalDateTime.now());
        when(applicationCatalogClient.findApplication(APPLICATION_ID)).thenReturn(application);
        when(applicationCatalogClient.findService(SERVICE_ID)).thenReturn(service);
    }

    private Service service(PricingType pricingType, String price) {
        return new Service(SERVICE_ID, "Тестовая услуга", "", new BigDecimal(price), pricingType);
    }

    private void givenSuccessfulGateway(String amount) {
        when(paymentGateway.pay(APPLICATION_ID, new BigDecimal(amount)))
                .thenReturn(PaymentResult.success("TEST-TRANSACTION"));
    }

    private void givenPaymentWillBeSaved() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }
}
