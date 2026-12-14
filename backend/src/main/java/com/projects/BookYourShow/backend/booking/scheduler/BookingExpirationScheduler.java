package com.projects.BookYourShow.backend.booking.scheduler;

import com.projects.BookYourShow.backend.booking.repository.BookingRepository;
import com.projects.BookYourShow.backend.booking.service.BookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "booking.expiration.enabled", havingValue = "true", matchIfMissing = true)
public class BookingExpirationScheduler {
    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private static final int BATCH_SIZE = 100;

    @Scheduled(fixedDelayString = "${booking.expiration.check-interval:PT30S}",
            initialDelayString = "${booking.expiration.check-interval:PT30S}")
    public void releaseExpiredBookings() {
        LocalDateTime cutoff = LocalDateTime.now();
        long afterId = 0;
        List<Long> bookingIds;
        do {
            bookingIds = bookingRepository.findExpiredPendingBookingIds(cutoff, afterId, PageRequest.of(0, BATCH_SIZE));
            for (Long bookingId : bookingIds) {
                try {
                    // Each booking commits independently; another application instance may already have handled it.
                    bookingService.cancelExpiredBooking(bookingId);
                } catch (RuntimeException exception) {
                    log.error("Could not expire booking {}", bookingId, exception);
                }
                afterId = bookingId;
            }
        } while (bookingIds.size() == BATCH_SIZE);
    }
}
