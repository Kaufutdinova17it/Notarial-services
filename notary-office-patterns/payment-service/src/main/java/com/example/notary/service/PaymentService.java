package com.example.notary.service;

import com.example.notary.model.Application;
import com.example.notary.model.Payment;
import com.example.notary.model.PaymentStatus;
import com.example.notary.model.Service;
import com.example.notary.patterns.behavioral.strategy.PricingContext;
import com.example.notary.patterns.behavioral.strategy.PricingStrategy;
import com.example.notary.patterns.structural.adapter.PaymentGateway;
import com.example.notary.patterns.structural.adapter.PaymentResult;
import com.example.notary.payment.ApplicationCatalogClient;
import com.example.notary.repository.PaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ApplicationCatalogClient applicationCatalogClient;
    private final PaymentGateway paymentGateway;

    public PaymentService(PaymentRepository paymentRepository,
                          ApplicationCatalogClient applicationCatalogClient,
                          PaymentGateway paymentGateway) {
        this.paymentRepository = paymentRepository;
        this.applicationCatalogClient = applicationCatalogClient;
        this.paymentGateway = paymentGateway;
    }

    public Payment payForApplication(long applicationId, PricingContext context) {
        Application application = applicationCatalogClient.findApplication(applicationId);
        Service service = applicationCatalogClient.findService(application.getServiceId());
        PricingStrategy strategy = PricingStrategy.forPricingType(service.getPricingType());
        return payForApplication(applicationId, strategy, context);
    }

    public Payment payForApplication(long applicationId, PricingStrategy strategy, PricingContext context) {
        Application application = applicationCatalogClient.findApplication(applicationId);
        Service service = applicationCatalogClient.findService(application.getServiceId());

        BigDecimal amount = strategy.calculate(service, context);
        PaymentResult result = paymentGateway.pay(applicationId, amount);

        Payment payment = new Payment(null, applicationId, amount,
                result.isSuccess() ? PaymentStatus.PAID : PaymentStatus.FAILED,
                LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);
        if (!result.isSuccess()) {
            throw new IllegalStateException("Платёж не прошёл: " + result.getMessage());
        }
        return saved;
    }

    public Payment findById(long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Платёж #" + id + " не найден"));
    }

    public List<Payment> findByApplicationId(long applicationId) {
        return paymentRepository.findByApplicationId(applicationId);
    }

    public List<Payment> findAll() {
        return paymentRepository.findAll();
    }
}
