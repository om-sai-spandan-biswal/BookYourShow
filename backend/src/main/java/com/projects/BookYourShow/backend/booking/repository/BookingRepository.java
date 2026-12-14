package com.projects.BookYourShow.backend.booking.repository;

import com.projects.BookYourShow.backend.booking.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :bookingId")
    Optional<Booking> findByIdForUpdate(@Param("bookingId") Long bookingId);

    @Query("""
            SELECT b.id FROM Booking b
            WHERE b.status = com.projects.BookYourShow.backend.booking.enums.BookingStatus.PENDING
              AND b.expiryAt <= :cutoff AND b.id > :afterId
            ORDER BY b.id
            """)
    List<Long> findExpiredPendingBookingIds(@Param("cutoff") LocalDateTime cutoff,
                                          @Param("afterId") Long afterId, Pageable pageable);
}
