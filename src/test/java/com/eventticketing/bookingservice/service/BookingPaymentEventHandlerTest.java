package com.eventticketing.bookingservice.service;

import com.eventticketing.bookingservice.dto.event.PaymentEventDto;
import com.eventticketing.bookingservice.entity.Booking;
import com.eventticketing.bookingservice.entity.ProcessedPaymentEvent;
import com.eventticketing.bookingservice.enums.BookingStatus;
import com.eventticketing.bookingservice.exception.InvalidBookingStateException;
import com.eventticketing.bookingservice.exception.ResourceNotFoundException;
import com.eventticketing.bookingservice.repository.BookingRepository;
import com.eventticketing.bookingservice.repository.ProcessedPaymentEventRepository;
import com.eventticketing.bookingservice.service.impl.BookingPaymentEventHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookingPaymentEventHandlerTest {

    private final BookingRepository bookingRepository =
            mock(BookingRepository.class);

    private final ProcessedPaymentEventRepository processedRepository =
            mock(ProcessedPaymentEventRepository.class);

    private final BookingPaymentEventHandler handler =
            new BookingPaymentEventHandler(
                    processedRepository, bookingRepository
            );

    private final PaymentEventDto event = mock(PaymentEventDto.class);

    private final UUID eventId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private Booking booking;

    @BeforeEach
    void setUp() {
        booking = Booking.builder()
                .id(bookingId)
                .userId(userId)
                .status(BookingStatus.PENDING_PAYMENT)
                .build();

        when(event.getEventId()).thenReturn(eventId);
        when(event.getBookingId()).thenReturn(bookingId);
        when(event.getUserId()).thenReturn(userId);
    }

    @Test
    void shouldConfirmBookingAfterSuccessfulPayment() {
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(booking));

        handler.handlePaymentCompleted(event);

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());

        verify(bookingRepository).save(booking);
        verify(processedRepository)
                .save(any(ProcessedPaymentEvent.class));
    }

    @Test
    void shouldMarkBookingFailedAfterFailedPayment() {
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(booking));

        handler.handlePaymentFailed(event);

        assertEquals(BookingStatus.FAILED, booking.getStatus());

        verify(bookingRepository).save(booking);
        verify(processedRepository)
                .save(any(ProcessedPaymentEvent.class));
    }

    @Test
    void shouldIgnoreDuplicateCompletedPayment() {
        when(processedRepository.existsById(eventId))
                .thenReturn(true);

        handler.handlePaymentCompleted(event);

        verifyNoInteractions(bookingRepository);
        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldIgnoreDuplicateFailedPayment() {
        when(processedRepository.existsById(eventId))
                .thenReturn(true);

        handler.handlePaymentFailed(event);

        verifyNoInteractions(bookingRepository);
        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldRejectMissingBookingForCompletedPayment() {
        assertThrows(
                ResourceNotFoundException.class,
                () -> handler.handlePaymentCompleted(event)
        );

        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldRejectMissingBookingForFailedPayment() {
        assertThrows(
                IllegalStateException.class,
                () -> handler.handlePaymentFailed(event)
        );

        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidBookingStateForCompletedPayment() {
        booking.setStatus(BookingStatus.CANCELLED);

        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(booking));

        assertThrows(
                InvalidBookingStateException.class,
                () -> handler.handlePaymentCompleted(event)
        );

        verify(bookingRepository, never()).save(any());
        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidBookingStateForFailedPayment() {
        booking.setStatus(BookingStatus.CONFIRMED);

        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(booking));

        assertThrows(
                IllegalStateException.class,
                () -> handler.handlePaymentFailed(event)
        );

        verify(bookingRepository, never()).save(any());
        verify(processedRepository, never()).save(any());
    }

    @Test
    void shouldRejectPaymentUserMismatch() {
        when(event.getUserId()).thenReturn(UUID.randomUUID());

        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(booking));

        assertThrows(
                IllegalStateException.class,
                () -> handler.handlePaymentCompleted(event)
        );

        assertEquals(
                BookingStatus.PENDING_PAYMENT,
                booking.getStatus()
        );

        verify(bookingRepository, never()).save(any());
        verify(processedRepository, never()).save(any());
    }
}