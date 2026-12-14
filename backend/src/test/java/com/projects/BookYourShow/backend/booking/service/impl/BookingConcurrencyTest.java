package com.projects.BookYourShow.backend.booking.service.impl;

import com.projects.BookYourShow.backend.auth.service.AuthService;
import com.projects.BookYourShow.backend.booking.dto.BookingRequest;
import com.projects.BookYourShow.backend.booking.entity.*;
import com.projects.BookYourShow.backend.booking.enums.BookingStatus;
import com.projects.BookYourShow.backend.booking.mapper.BookingMapper;
import com.projects.BookYourShow.backend.booking.repository.BookingRepository;
import com.projects.BookYourShow.backend.shared.exceptions.ConflictException;
import com.projects.BookYourShow.backend.show.entity.ShowSeat;
import com.projects.BookYourShow.backend.show.enums.ShowSeatStatus;
import com.projects.BookYourShow.backend.support.RepositoryTestSupport;
import com.projects.BookYourShow.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = "spring.jpa.properties.hibernate.jdbc.batch_size=1")
@Import({BookingServiceImpl.class, BookingConcurrencyTest.Config.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BookingConcurrencyTest extends RepositoryTestSupport {
    @Autowired BookingServiceImpl service;
    @Autowired BookingRepository bookings;
    @Autowired AuthService auth;
    @Autowired PlatformTransactionManager transactionManager;

    @TestConfiguration
    static class Config {
        @Bean AuthService authService() { return mock(AuthService.class); }
        @Bean BookingMapper bookingMapper() { return Mappers.getMapper(BookingMapper.class); }
    }

    private record Fixture(Long bookingId, Long seatId, User owner) {}

    private Fixture fixture() { return fixture(false); }

    private Fixture fixture(boolean expired) {
        return transaction().execute(status -> {
            User owner = user(UUID.randomUUID() + "@example.com");
            var show = show(movie("Film"), screen(theater("Pune")), date, 10);
            ShowSeat seat = showSeat(show, 1, ShowSeatStatus.LOCKED);
            Booking booking = persist(Booking.builder().user(owner).showId(show.getId())
                    .status(BookingStatus.PENDING).expiryAt(java.time.LocalDateTime.now().plusMinutes(expired ? -1 : 10)).totalAmount(BigDecimal.valueOf(200)).build());
            BookingSeat bookingSeat = persist(BookingSeat.builder().booking(booking).showSeat(seat).build());
            booking.setBookingSeats(List.of(bookingSeat));
            return new Fixture(booking.getId(), seat.getId(), owner);
        });
    }

    @Test void concurrentCancellationsSerializeAndDoNotReleaseARebookedSeat() throws Exception {
        Fixture fixture = fixture();
        when(auth.getCurrentUser()).thenReturn(fixture.owner());
        runCompeting(() -> service.cancelBooking(fixture.bookingId()),
                () -> service.cancelBooking(fixture.bookingId()), false);

        service.bookShow(new BookingRequest(List.of(fixture.seatId())));
        service.cancelBooking(fixture.bookingId());
        assertState(fixture, BookingStatus.CANCELLED, ShowSeatStatus.LOCKED);
    }

    @Test void cancellationWaitsForConfirmationAndCannotReleaseBookedSeats() throws Exception {
        Fixture fixture = fixture();
        when(auth.getCurrentUser()).thenReturn(fixture.owner());
        runCompeting(() -> service.confirmBooking(fixture.bookingId()),
                () -> service.cancelBooking(fixture.bookingId()), true);
        assertState(fixture, BookingStatus.CONFIRMED, ShowSeatStatus.BOOKED);
    }

    @Test void confirmationWaitsForCancellationAndCannotConfirmCancelledBooking() throws Exception {
        Fixture fixture = fixture();
        when(auth.getCurrentUser()).thenReturn(fixture.owner());
        runCompeting(() -> service.cancelBooking(fixture.bookingId()),
                () -> service.confirmBooking(fixture.bookingId()), true);
        assertState(fixture, BookingStatus.CANCELLED, ShowSeatStatus.AVAILABLE);
    }

    @Test void concurrentConfirmationsAreIdempotent() throws Exception {
        Fixture fixture = fixture();
        runCompeting(() -> service.confirmBooking(fixture.bookingId()),
                () -> service.confirmBooking(fixture.bookingId()), false);
        assertState(fixture, BookingStatus.CONFIRMED, ShowSeatStatus.BOOKED);
    }

    @Test void schedulerCancelsExpiredBookingsAndPreservesOtherBookings() {
        Fixture expired = fixture(true);
        Fixture pending = fixture();
        Fixture confirmed = fixture();
        service.confirmBooking(confirmed.bookingId());
        new com.projects.BookYourShow.backend.booking.scheduler.BookingExpirationScheduler(bookings, service)
                .releaseExpiredBookings();
        assertState(expired, BookingStatus.CANCELLED, ShowSeatStatus.AVAILABLE);
        assertState(pending, BookingStatus.PENDING, ShowSeatStatus.LOCKED);
        assertState(confirmed, BookingStatus.CONFIRMED, ShowSeatStatus.BOOKED);

        when(auth.getCurrentUser()).thenReturn(expired.owner());
        service.bookShow(new BookingRequest(List.of(expired.seatId())));
        assertFalse(service.cancelExpiredBooking(expired.bookingId()));
        assertState(expired, BookingStatus.CANCELLED, ShowSeatStatus.LOCKED);
    }

    @Test void competingExpirationRunsAreIdempotent() throws Exception {
        Fixture expired = fixture(true);
        runCompeting(() -> assertTrue(service.cancelExpiredBooking(expired.bookingId())),
                () -> assertFalse(service.cancelExpiredBooking(expired.bookingId())), false);
        assertState(expired, BookingStatus.CANCELLED, ShowSeatStatus.AVAILABLE);
    }

    @Test void confirmationCannotWinAfterExpiration() throws Exception {
        Fixture expired = fixture(true);
        runCompeting(() -> assertTrue(service.cancelExpiredBooking(expired.bookingId())),
                () -> service.confirmBooking(expired.bookingId()), true);
        assertState(expired, BookingStatus.CANCELLED, ShowSeatStatus.AVAILABLE);
    }

    @Test void expirationWaitsForConfirmationAndPreservesBookedSeats() throws Exception {
        Fixture pending = fixture();
        runCompeting(() -> service.confirmBooking(pending.bookingId()),
                () -> assertFalse(service.cancelExpiredBooking(pending.bookingId())), false);
        assertState(pending, BookingStatus.CONFIRMED, ShowSeatStatus.BOOKED);
    }

    private void assertState(Fixture fixture, BookingStatus bookingStatus, ShowSeatStatus seatStatus) {
        transaction().executeWithoutResult(status -> {
            assertEquals(bookingStatus, bookings.findById(fixture.bookingId()).orElseThrow().getStatus());
            assertEquals(seatStatus, em.find(ShowSeat.class, fixture.seatId()).getStatus());
        });
    }

    private TransactionTemplate transaction() { return new TransactionTemplate(transactionManager); }

    private void runCompeting(Runnable firstAction, Runnable secondAction, boolean secondConflicts) throws Exception {
        var firstHasLock = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> first = executor.submit(() -> transaction().executeWithoutResult(status -> {
                firstAction.run();
                firstHasLock.countDown();
                await(releaseFirst);
            }));
            try {
                assertTrue(firstHasLock.await(5, TimeUnit.SECONDS));
                Future<?> second = executor.submit(() -> {
                    secondStarted.countDown();
                    secondAction.run();
                });
                assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> second.get(300, TimeUnit.MILLISECONDS),
                        "Second operation must wait for the booking lock");
                releaseFirst.countDown();
                first.get(5, TimeUnit.SECONDS);
                if (secondConflicts) {
                    ExecutionException exception = assertThrows(ExecutionException.class, () -> second.get(5, TimeUnit.SECONDS));
                    assertInstanceOf(ConflictException.class, exception.getCause());
                } else {
                    second.get(5, TimeUnit.SECONDS);
                }
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Transaction coordination timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
