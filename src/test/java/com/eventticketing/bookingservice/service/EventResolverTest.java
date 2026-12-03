package com.eventticketing.bookingservice.service;

import com.eventticketing.bookingservice.dto.response.EventResponseDto;
import com.eventticketing.bookingservice.exception.InsufficientTicketsException;
import com.eventticketing.bookingservice.exception.ResourceNotFoundException;
import com.eventticketing.bookingservice.service.client.EventServiceClient;
import com.eventticketing.bookingservice.service.impl.EventResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventResolverTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private EventServiceClient eventServiceClient;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private EventResolver resolver;

    private final UUID eventId = UUID.randomUUID();

    private EventResponseDto event(int tickets) {
        return EventResponseDto.builder()
                .id(eventId)
                .availableTickets(tickets)
                .build();
    }

    @Test
    void shouldReturnCachedEvent() {
        EventResponseDto expected = event(10);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get("event::" + eventId))
                .thenReturn("{}");

        when(objectMapper.readValue("{}", EventResponseDto.class))
                .thenReturn(expected);

        assertSame(expected, resolver.getValidatedEvent(eventId, 2));

        verifyNoInteractions(eventServiceClient);
    }

    @Test
    void shouldFallbackToEventServiceOnCacheMiss() {
        EventResponseDto expected = event(10);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(eventServiceClient.getEventById(eventId))
                .thenReturn(expected);

        assertSame(expected, resolver.getValidatedEvent(eventId, 2));
    }

    @Test
    void shouldFallbackWhenRedisFails() {
        EventResponseDto expected = event(10);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(valueOperations.get("event::" + eventId))
                .thenThrow(new IllegalStateException("Redis unavailable"));

        when(eventServiceClient.getEventById(eventId))
                .thenReturn(expected);

        assertSame(expected, resolver.getValidatedEvent(eventId, 2));
    }

    @Test
    void shouldRejectMissingEvent() {
        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        assertThrows(
                ResourceNotFoundException.class,
                () -> resolver.getValidatedEvent(eventId, 2)
        );
    }

    @Test
    void shouldRejectFailedFeignRequest() {
        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(eventServiceClient.getEventById(eventId))
                .thenThrow(new IllegalStateException("Service unavailable"));

        assertThrows(
                ResourceNotFoundException.class,
                () -> resolver.getValidatedEvent(eventId, 2)
        );
    }

    @Test
    void shouldRejectInsufficientTickets() {
        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);

        when(eventServiceClient.getEventById(eventId))
                .thenReturn(event(1));

        assertThrows(
                InsufficientTicketsException.class,
                () -> resolver.getValidatedEvent(eventId, 2)
        );
    }
}