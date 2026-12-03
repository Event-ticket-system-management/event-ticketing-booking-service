package com.eventticketing.bookingservice.consumer;

import com.eventticketing.bookingservice.dto.event.PaymentEventDto;
import com.eventticketing.bookingservice.service.impl.BookingPaymentEventHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentEventConsumerTest {

    @Mock
    private BookingPaymentEventHandler handler;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private PaymentEventConsumer consumer;

    @Test
    void shouldProcessValidCompletedPayment() {
        PaymentEventDto event = mock(PaymentEventDto.class);

        when(event.getEventType()).thenReturn("payment.completed");
        when(event.getStatus()).thenReturn("SUCCESS");

        when(objectMapper.readValue("{}", PaymentEventDto.class))
                .thenReturn(event);

        consumer.consumePaymentEvent("{}");

        verify(handler).handlePaymentCompleted(event);
        verifyNoMoreInteractions(handler);
    }

    @Test
    void shouldProcessValidFailedPayment() {
        PaymentEventDto event = mock(PaymentEventDto.class);

        when(event.getEventType()).thenReturn("payment.failed");
        when(event.getStatus()).thenReturn("FAILED");

        when(objectMapper.readValue("{}", PaymentEventDto.class))
                .thenReturn(event);

        consumer.consumePaymentFailed("{}");

        verify(handler).handlePaymentFailed(event);
        verifyNoMoreInteractions(handler);
    }

    @ParameterizedTest
    @CsvSource({
            "payment.failed, SUCCESS",
            "payment.completed, FAILED"
    })
    void shouldRejectInvalidCompletedPayment(
            String type, String status
    ) {
        PaymentEventDto event = mock(PaymentEventDto.class);

        when(event.getEventType()).thenReturn(type);
        lenient().when(event.getStatus()).thenReturn(status);

        when(objectMapper.readValue("{}", PaymentEventDto.class))
                .thenReturn(event);

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consumePaymentEvent("{}")
        );

        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @CsvSource({
            "payment.completed, FAILED",
            "payment.failed, SUCCESS"
    })
    void shouldRejectInvalidFailedPayment(
            String type, String status
    ) {
        PaymentEventDto event = mock(PaymentEventDto.class);

        when(event.getEventType()).thenReturn(type);
        lenient().when(event.getStatus()).thenReturn(status);

        when(objectMapper.readValue("{}", PaymentEventDto.class))
                .thenReturn(event);

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consumePaymentFailed("{}")
        );

        verifyNoInteractions(handler);
    }
}