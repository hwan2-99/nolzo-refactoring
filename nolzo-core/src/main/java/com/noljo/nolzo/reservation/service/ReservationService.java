package com.noljo.nolzo.reservation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.event.entity.Event;
import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import com.noljo.nolzo.global.aop.idempotent.Idempotent;
import com.noljo.nolzo.global.error.exception.DuplicateRequestException;
import com.noljo.nolzo.global.idempotency.IdempotencyHashGenerator;
import com.noljo.nolzo.member.entity.Member;
import com.noljo.nolzo.member.application.port.out.MemberPersistencePort;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import com.noljo.nolzo.outbox.application.port.out.SaveOutboxEventPort;
import com.noljo.nolzo.outbox.domain.OutboxEvent;
import com.noljo.nolzo.outbox.domain.OutboxEventType;
import com.noljo.nolzo.payment.entity.Payment;
import com.noljo.nolzo.payment.application.port.out.PaymentPersistencePort;
import com.noljo.nolzo.reservation.application.port.in.ReservationUseCase;
import com.noljo.nolzo.reservation.application.port.out.ReservationQueuePort;
import com.noljo.nolzo.reservation.dto.EventDateTimeResponse;
import com.noljo.nolzo.reservation.dto.ReservationCancelResponse;
import com.noljo.nolzo.reservation.dto.ReservationEventInfo;
import com.noljo.nolzo.reservation.dto.ReservationRequest;
import com.noljo.nolzo.reservation.dto.ReservationResponse;
import com.noljo.nolzo.reservation.entity.Reservation;
import com.noljo.nolzo.reservation.entity.ReservationStatus;
import com.noljo.nolzo.reservation.application.port.out.ReservationPersistencePort;
import com.noljo.nolzo.schedule.entity.Schedule;
import com.noljo.nolzo.seat.entity.Seat;
import com.noljo.nolzo.seat.entity.SeatStatus;
import com.noljo.nolzo.seat.application.port.in.SeatUseCase;
import com.noljo.nolzo.seat.application.port.out.SeatHoldPort;
import com.noljo.nolzo.ticket.entity.Ticket;
import com.noljo.nolzo.ticket.application.port.in.TicketUseCase;
import java.time.LocalDate;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationService implements ReservationUseCase {
    private static final String RESERVATION_NUMBER_PREFIX = "NOLZO";
    private static final int YEAR_SUFFIX_LENGTH = 2;
    private static final int RESERVATION_NUMBER_COUNT = 1;
    private static final Duration SEAT_HOLD_TTL = Duration.ofMinutes(5);

    private final ReservationPersistencePort reservationPersistencePort;
    private final MemberPersistencePort memberPersistencePort;
    private final EventPersistencePort eventPersistencePort;
    private final SeatUseCase seatUseCase;
    private final SeatHoldPort seatHoldPort;
    private final PaymentPersistencePort paymentPersistencePort;
    private final TicketUseCase ticketUseCase;
    private final ReservationQueuePort reservationQueuePort;
    private final SaveOutboxEventPort saveOutboxEventPort;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

//    @Transactional
//    @Idempotent(prefix = "reservation:succeed:", key = "#memberId")
//    public ReservationResponse create(Long memberId, ReservationRequest request) {
//        Member member = memberPersistencePort.getOrThrow(memberId);
//        int totalPrice = request.calculateTotalPrice();
//        Reservation reservation = new Reservation(ReservationStatus.PENDING, totalPrice,
//                createReservationNumber(), member);
//
//        seatUseCase.updateWithReservation(request.seats());
//        createTicket(request.seats(), reservation);
//
//        return ReservationResponse.from(reservationPersistencePort.save(reservation));
//    }

    @Idempotent(
            prefix = "idempotency:reservation:",
            key = "#memberId + ':' + #idemKey",
            request = "#request.idempotencyFingerprint()"
    )
    public ReservationResponse create(Long memberId, ReservationRequest request, String idemKey) {
        String requestHash = IdempotencyHashGenerator.sha256(request.idempotencyFingerprint());
        ReservationResponse existingResponse = findExistingResponse(memberId, idemKey, requestHash);
        if (existingResponse != null) {
            return existingResponse;
        }

        reservationQueuePort.validateQueue(request.eventId(), memberId);

        try {
            return Objects.requireNonNull(transactionTemplate.execute(status ->
                    createReservation(memberId, request, idemKey, requestHash)
            ));

        } catch (DataIntegrityViolationException e) {
            ReservationResponse duplicatedResponse = findExistingResponse(memberId, idemKey, requestHash);
            if (duplicatedResponse == null) {
                throw e;
            }
            return duplicatedResponse;

        } catch (Exception e) {
            reservationQueuePort.leaveEntrance(request.eventId(), memberId);
            throw e;
        }
    }

    private ReservationResponse createReservation(
            Long memberId,
            ReservationRequest request,
            String idemKey,
            String requestHash
    ) {
        List<Long> seatIds = getSortedSeatIds(request.seats());
        Member member = memberPersistencePort.getOrThrow(memberId);
        int totalPrice = request.calculateTotalPrice();
        Reservation reservation = new Reservation(
                ReservationStatus.PENDING,
                totalPrice,
                createReservationNumber(),
                member,
                idemKey,
                requestHash
        );

        reservationPersistencePort.saveAndFlush(reservation);

        String holdOwner = memberId + ":" + idemKey;
        holdSeatsOrThrow(seatIds, holdOwner);
        seatUseCase.updateWithReservation(request.seats());
        createTicket(request.seats(), reservation);
        reservationQueuePort.markReserved(request.eventId(), memberId);
        return ReservationResponse.from(reservation);
    }

    private ReservationResponse findExistingResponse(
            Long memberId,
            String idemKey,
            String requestHash
    ) {
        return reservationPersistencePort.findByMemberIdAndIdempotencyKey(memberId, idemKey)
                .map(existing -> {
                    if (existing.getIdempotencyRequestHash() != null
                            && !existing.getIdempotencyRequestHash().equals(requestHash)) {
                        throw new DuplicateRequestException(
                                "동일한 Idempotency-Key를 다른 예약 요청에 사용할 수 없습니다."
                        );
                    }
                    return ReservationResponse.from(existing);
                })
                .orElse(null);
    }

    private List<Long> getSortedSeatIds(List<Seat> seats) {
        if (seats == null || seats.isEmpty()) {
            throw new IllegalArgumentException("예매할 좌석이 필요합니다.");
        }
        if (seats.stream().anyMatch(seat -> seat == null || seat.getId() == null)) {
            throw new IllegalArgumentException("유효하지 않은 좌석이 포함되어 있습니다.");
        }

        List<Long> seatIds = seats.stream()
                .map(Seat::getId)
                .sorted()
                .toList();

        if (seatIds.stream().distinct().count() != seatIds.size()) {
            throw new IllegalArgumentException("중복된 좌석이 포함되어 있습니다.");
        }

        return seatIds;
    }

    private void holdSeatsOrThrow(List<Long> seatIds, String holdOwner) {
        if (!seatHoldPort.tryHold(seatIds, holdOwner, SEAT_HOLD_TTL)) {
            throw new com.noljo.nolzo.global.error.exception.SeatException(
                    "선택한 좌석 중 이미 다른 사용자가 선점한 좌석이 있습니다.");
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    releaseSeatHoldSafely(seatIds, holdOwner);
                }
            }
        });
    }

    private String createReservationNumber() {
        String yearSuffix = String.valueOf(LocalDate.now().getYear()).substring(YEAR_SUFFIX_LENGTH);
        int reservationNumber = (int) reservationPersistencePort.count() + RESERVATION_NUMBER_COUNT;
        String reservationId = String.format("%05d", reservationNumber);

        return RESERVATION_NUMBER_PREFIX + yearSuffix + reservationId;
    }

    @Transactional(readOnly = true)
    public EventDateTimeResponse readSelectedEventDateTime(Long eventId, LocalDate selectDate, LocalTime selectTime) {

        Event event = eventPersistencePort.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("해당 이벤트가 존재하지 않습니다."));

        Schedule schedule = event.getSchedules().stream()
                .filter(s -> s.getShowDate().equals(selectDate) && s.getShowTime().equals(selectTime))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("선택한 날짜와 시간의 스케줄이 존재하지 않습니다."));

        return EventDateTimeResponse.fromSchedule(schedule);
    }


    @Transactional(readOnly = true)
    public List<ReservationEventInfo> findReservations(Long memberId) {
        return reservationPersistencePort.findReservationsByMemberId(memberId).stream()
                .map(r -> ReservationEventInfo.of(
                        r.getTickets().get(0).getSeat().getSchedule().getEvent(),
                        r))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReservationEventInfo> findReservationsConfirmed(Long memberId) {
        return reservationPersistencePort.findReservationsStatusConfirmedByMemberId(memberId).stream()
                .map(r -> ReservationEventInfo.of(
                        r.getTickets().get(0).getSeat().getSchedule().getEvent(),
                        r))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReservationEventInfo> findTicketsUsed(Long memberId) {
        return reservationPersistencePort.findTicketStatusUsedByMemberId(memberId).stream()
                .map(r -> ReservationEventInfo.of(
                        r.getTickets().get(0).getSeat().getSchedule().getEvent(),
                        r))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReservationEventInfo> findCancelReservations(Long memberId) {
        List<Reservation> reservations = reservationPersistencePort.findCanceledReservationsFetchAll(memberId);

        return reservations.stream()
                .map(reservation -> {
                    Ticket ticket = reservation.getTickets().get(0); // 첫 번째 티켓 기준
                    Event event = ticket.getSeat().getSchedule().getEvent();
                    // 정확한 Schedule 정보는 없음
                    return ReservationEventInfo.of(event, reservation);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public ReservationEventInfo findReservationDetails(Long memberId, Long reservationId) {
        Reservation reservation = reservationPersistencePort.findReservationDetailsByMemberId(memberId, reservationId);
        Payment payment = paymentPersistencePort.findPaymentByMemberIdAndReservationId(memberId, reservation.getId());

        Event event = reservation.getTickets().stream()
                .findFirst()
                .map(ticket -> ticket.getSeat().getSchedule().getEvent())
                .orElseThrow(() -> new IllegalStateException("예약에 연결된 공연이 없습니다."));

        return ReservationEventInfo.detailsOf(event, reservation, payment);
    }

    private void createTicket(List<Seat> seats, Reservation reservation) {
        for (Seat seat : seats) {
            ticketUseCase.create(reservation, seat.getId());
        }
    }

    @Transactional
    public ReservationCancelResponse cancelReservationById(Long memberId, Long reservationId) {
        Reservation reservation = reservationPersistencePort.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("해당 예약 정보가 없습니다"));

        if (!reservation.getMember().getId().equals(memberId)) {
            throw new IllegalArgumentException("해당 예약자만 예약을 취소할 수 있습니다");
        }

        reservation.softDelete();
        reservation.updateStatus(ReservationStatus.CANCELLED);
        reservation.cancelAllTickets();
        publishSeatAvailableEvents(reservation.getTickets());
        releaseSeatHoldAfterCommit(reservation);

        return ReservationCancelResponse.from(reservation);
    }

    @Transactional
    public void cancelUnpaidReservations(LocalDateTime deadline) {
        List<Reservation> overdueReservations =
                reservationPersistencePort.findByStatusAndCreatedAtBefore(ReservationStatus.PENDING, deadline);

        for (Reservation reservation : overdueReservations) {
            log.info("자동 취소 처리: reservationId = {}", reservation.getId());
            seatUseCase.updateWithPayment(reservation.getTickets(), SeatStatus.AVAILABLE);
            publishSeatAvailableEvents(reservation.getTickets());
            reservationPersistencePort.delete(reservation);
            releaseSeatHoldAfterCommit(reservation);
        }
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
            log.error("Redis 좌석 선점 해제에 실패했습니다. seatIds={}", seatIds, e);
        }
    }

    private void publishSeatAvailableEvents(List<Ticket> tickets) {
        List<SeatAvailableEvent> events = new ArrayList<>();

        for (Ticket ticket : tickets) {
            Seat seat = ticket.getSeat();
            events.add(new SeatAvailableEvent(
                    seat.getSchedule().getEvent().getId(),
                    seat.getSchedule().getId(),
                    seat.getId(),
                    seat.getSeatSection(),
                    LocalDateTime.now()
            ));
        }

        events.forEach(this::saveOutboxEvent);
    }

    private void saveOutboxEvent(SeatAvailableEvent event) {
        try {
            saveOutboxEventPort.save(new OutboxEvent(
                    "RESERVATION",
                    event.seatId(),
                    OutboxEventType.SEAT_AVAILABLE,
                    objectMapper.writeValueAsString(event)
            ));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Outbox payload 직렬화에 실패했습니다.", e);
        }
    }
}
