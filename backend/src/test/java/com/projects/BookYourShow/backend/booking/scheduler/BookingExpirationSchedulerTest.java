package com.projects.BookYourShow.backend.booking.scheduler;

import com.projects.BookYourShow.backend.booking.repository.BookingRepository;
import com.projects.BookYourShow.backend.booking.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.LongStream;
import static org.mockito.Mockito.*;

class BookingExpirationSchedulerTest {
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final BookingService service = mock(BookingService.class);
    private final BookingExpirationScheduler scheduler = new BookingExpirationScheduler(bookings, service);

    @Test void emptyScanDoesNotCallService() {
        scheduler.releaseExpiredBookings();
        verifyNoInteractions(service);
    }

    @Test void continuesAfterFailureAndMovesToNextPageWithoutSkippingCandidates() {
        List<Long> firstPage = LongStream.rangeClosed(1,100).boxed().toList();
        when(bookings.findExpiredPendingBookingIds(any(),eq(0L),any())).thenReturn(firstPage);
        when(bookings.findExpiredPendingBookingIds(any(),eq(100L),any())).thenReturn(List.of(101L));
        when(service.cancelExpiredBooking(1L)).thenThrow(new IllegalStateException("Seat mismatch"));

        scheduler.releaseExpiredBookings();

        firstPage.forEach(id -> verify(service).cancelExpiredBooking(id));
        verify(service).cancelExpiredBooking(101L);
        var cutoff = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        verify(bookings).findExpiredPendingBookingIds(cutoff.capture(),eq(0L),eq(PageRequest.of(0,100)));
        verify(bookings).findExpiredPendingBookingIds(eq(cutoff.getValue()),eq(100L),eq(PageRequest.of(0,100)));
    }
}
