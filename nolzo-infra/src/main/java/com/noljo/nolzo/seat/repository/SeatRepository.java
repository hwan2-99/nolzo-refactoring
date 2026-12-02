package com.noljo.nolzo.seat.repository;

import com.noljo.nolzo.seat.entity.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Seat s
               SET s.status = com.noljo.nolzo.seat.entity.SeatStatus.WAITING
             WHERE s.id = :id
               AND s.status = com.noljo.nolzo.seat.entity.SeatStatus.AVAILABLE
            """)
    int holdIfAvailable(@Param("id") Long id);
}
