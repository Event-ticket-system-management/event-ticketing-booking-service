package com.eventticketing.bookingservice.scheduler;

import com.eventticketing.bookingservice.entity.OutboxEvent;
import com.eventticketing.bookingservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    @Mock
    private OutboxEventRepository repository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private CompletableFuture<SendResult<String, String>> future;

    @InjectMocks
    private OutboxPublisherScheduler scheduler;

    private OutboxEvent event(int retryCount) {
        return OutboxEvent.builder()
                .aggregateType("BOOKING")
                .aggregateId("booking-123")
                .eventType("BOOKING_CREATE")
                .payload("{}")
                .processed(false)
                .retryCount(retryCount)
                .build();
    }

    @Test
    void shouldDoNothingWhenNoEventsExist() {
        when(repository.findUnprocessedEventsForUpdate())
                .thenReturn(List.of());

        scheduler.publishOutboxEvents();

        verifyNoInteractions(kafkaTemplate);
        verify(repository, never()).save(any());
    }

    @Test
    void shouldMarkEventProcessedAfterKafkaAcknowledgement() {
        OutboxEvent event = event(0);

        when(repository.findUnprocessedEventsForUpdate())
                .thenReturn(List.of(event));

        when(kafkaTemplate.send("booking.create", "booking-123", "{}"))
                .thenReturn(CompletableFuture.completedFuture(null));

        scheduler.publishOutboxEvents();

        assertTrue(event.isProcessed());
        assertNotNull(event.getProcessedAt());
        assertEquals(0, event.getRetryCount());

        verify(repository).save(event);
    }

    @Test
    void shouldIncrementRetryCountWhenPublishingFails() {
        OutboxEvent event = event(0);

        when(repository.findUnprocessedEventsForUpdate())
                .thenReturn(List.of(event));

        when(kafkaTemplate.send("booking.create", "booking-123", "{}"))
                .thenReturn(CompletableFuture.failedFuture(
                        new IllegalStateException("Kafka unavailable")
                ));

        scheduler.publishOutboxEvents();

        assertFalse(event.isProcessed());
        assertEquals(1, event.getRetryCount());

        verify(repository).save(event);
    }

    @Test
    void shouldStopBatchWhenKafkaTimesOut() throws Exception {
        OutboxEvent first = event(0);
        OutboxEvent second = event(0);

        when(repository.findUnprocessedEventsForUpdate())
                .thenReturn(List.of(first, second));

        when(kafkaTemplate.send("booking.create", "booking-123", "{}"))
                .thenReturn(future);

        when(future.get(3, TimeUnit.SECONDS))
                .thenThrow(new TimeoutException());

        scheduler.publishOutboxEvents();

        assertFalse(first.isProcessed());
        assertEquals(1, first.getRetryCount());

        assertFalse(second.isProcessed());
        assertEquals(0, second.getRetryCount());

        verify(kafkaTemplate, times(1))
                .send("booking.create", "booking-123", "{}");

        verify(repository).save(first);
        verify(repository, never()).save(second);
    }

    @Test
    void shouldRecordFailureAtMaximumRetryCount() {
        OutboxEvent event = event(4);

        when(repository.findUnprocessedEventsForUpdate())
                .thenReturn(List.of(event));

        when(kafkaTemplate.send("booking.create", "booking-123", "{}"))
                .thenReturn(CompletableFuture.failedFuture(
                        new IllegalStateException("Kafka unavailable")
                ));

        scheduler.publishOutboxEvents();

        assertEquals(5, event.getRetryCount());
        assertFalse(event.isProcessed());

        verify(repository).save(event);
    }
}