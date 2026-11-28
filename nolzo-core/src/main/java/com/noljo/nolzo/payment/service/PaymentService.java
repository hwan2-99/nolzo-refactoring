package com.noljo.nolzo.payment.service;

import com.noljo.nolzo.member.entity.Member;
import com.noljo.nolzo.member.application.port.out.MemberPersistencePort;
import com.noljo.nolzo.payment.application.port.in.PaymentUseCase;
import com.noljo.nolzo.payment.dto.PaymentRequest;
import com.noljo.nolzo.payment.dto.PaymentResponse;
import com.noljo.nolzo.payment.entity.Payment;
import com.noljo.nolzo.payment.application.port.out.PaymentPersistencePort;
import com.noljo.nolzo.reservation.entity.Reservation;
import com.noljo.nolzo.reservation.entity.ReservationStatus;
import com.noljo.nolzo.reservation.application.port.out.ReservationPersistencePort;
import com.noljo.nolzo.seat.entity.SeatStatus;
import com.noljo.nolzo.seat.application.port.in.SeatUseCase;
import com.noljo.nolzo.seat.application.port.out.SeatHoldPort;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Transactional
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService implements PaymentUseCase {
    private final PaymentPersistencePort paymentPersistencePort;
    private final MemberPersistencePort memberPersistencePort;
    private final ReservationPersistencePort reservationPersistencePort;
    private final SeatUseCase seatUseCase;
    private final SeatHoldPort seatHoldPort;

    //Todo 추루 트랜잭션 분리예정
    public PaymentResponse create(Long userId, PaymentRequest request) {
        Member member = memberPersistencePort.getOrThrow(userId);
        Reservation reservation = reservationPersistencePort.getOrThrow(request.reservationId());
        if (isCanceled(request)) {
            seatUseCase.updateWithPayment(reservation.getTickets(), SeatStatus.AVAILABLE);
            reservationPersistencePort.delete(reservation);
            releaseSeatHoldAfterCommit(reservation);
            return null;
        }
        Payment payment = paymentPersistencePort.save(new Payment(request.paymentMethod(), member, reservation));
        reservation.updateStatus(ReservationStatus.CONFIRMED);
        seatUseCase.updateWithPayment(reservation.getTickets(), SeatStatus.RESERVED);
        releaseSeatHoldAfterCommit(reservation);
        return PaymentResponse.from(payment);
    }

    private boolean isCanceled(PaymentRequest request) {
        return !request.paymentStatus().equals("SUCCESS");
    }

    private void releaseSeatHoldAfterCommit(Reservation reservation) {
        if (reservation.getIdempotencyKey() == null) {
            return;
        }

        List<Long> seatIds = reservation.getTickets().stream()
                .map(ticket -> ticket.getSeat().getId())
                .sorted()
                .toList();
        String holdOwner = reservation.getMember().getId() + ":" + reservation.getIdempotencyKey();

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                releaseSeatHoldSafely(seatIds, holdOwner);
            }
        });
    }

    private void releaseSeatHoldSafely(List<Long> seatIds, String holdOwner) {
        try {
            seatHoldPort.release(seatIds, holdOwner);
        } catch (RuntimeException e) {
            log.error("결제 완료 후 Redis 좌석 선점 해제에 실패했습니다. seatIds={}", seatIds, e);
        }
    }
}
