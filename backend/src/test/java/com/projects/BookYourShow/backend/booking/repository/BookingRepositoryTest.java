package com.projects.BookYourShow.backend.booking.repository;

import com.projects.BookYourShow.backend.booking.entity.Booking;
import com.projects.BookYourShow.backend.booking.enums.BookingStatus;
import com.projects.BookYourShow.backend.support.RepositoryTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BookingRepositoryTest extends RepositoryTestSupport {
    @Autowired BookingRepository repository;

    private Booking booking(BookingStatus status, LocalDateTime expiryAt) {
        return persist(Booking.builder().showId(1L).status(status).expiryAt(expiryAt)
                .totalAmount(BigDecimal.TEN).build());
    }

    @Test void expirationScanFiltersStatusIncludesDeadlineAndUsesKeysetPagination() {
        LocalDateTime cutoff = LocalDateTime.of(2026,11,1,10,0);
        var expired = booking(BookingStatus.PENDING, cutoff.minusSeconds(1));
        var deadline = booking(BookingStatus.PENDING, cutoff);
        booking(BookingStatus.PENDING, cutoff.plusSeconds(1));
        booking(BookingStatus.CONFIRMED, cutoff.minusMinutes(1));
        booking(BookingStatus.CANCELLED, cutoff.minusMinutes(1));
        em.flush(); em.clear();

        assertEquals(List.of(expired.getId()), repository.findExpiredPendingBookingIds(cutoff,0L,PageRequest.of(0,1)));
        assertEquals(List.of(deadline.getId()), repository.findExpiredPendingBookingIds(cutoff,expired.getId(),PageRequest.of(0,1)));
        assertTrue(repository.findExpiredPendingBookingIds(cutoff,deadline.getId(),PageRequest.of(0,1)).isEmpty());
    }
}
