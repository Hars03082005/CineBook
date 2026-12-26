package com.project.moviebooking.service;

import com.project.moviebooking.repository.BookingRepository;
import com.project.moviebooking.service.impl.BookingServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingHoldExpiration {
    private final BookingRepository bookings;
    private final BookingServiceImpl bookingService;

    @Scheduled(fixedDelayString = "${cinebook.expiration-scan-ms}")
    public void expireHolds() {
        for (var booking : bookings.findTop100ByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAtAsc(
                "PENDING", LocalDateTime.now())) {
            try {
                bookingService.expireBooking(booking.getId());
            } catch (RuntimeException e) {
                log.warn("Could not expire booking {}; will retry", booking.getId(), e);
            }
        }
    }
}
