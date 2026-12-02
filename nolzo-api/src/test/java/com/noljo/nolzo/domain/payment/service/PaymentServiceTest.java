package com.noljo.nolzo.domain.payment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.noljo.nolzo.event.entity.Event;
import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import com.noljo.nolzo.member.entity.Member;
import com.noljo.nolzo.member.application.port.out.MemberPersistencePort;
import com.noljo.nolzo.payment.dto.PaymentRequest;
import com.noljo.nolzo.payment.entity.Payment;
import com.noljo.nolzo.payment.entity.PaymentMethod;
import com.noljo.nolzo.payment.application.port.out.PaymentPersistencePort;
import com.noljo.nolzo.payment.service.PaymentService;
import com.noljo.nolzo.reservation.entity.Reservation;
import com.noljo.nolzo.reservation.entity.ReservationStatus;
import com.noljo.nolzo.reservation.application.port.out.ReservationPersistencePort;
import com.noljo.nolzo.schedule.entity.Schedule;
import com.noljo.nolzo.schedule.application.port.out.SchedulePersistencePort;
import com.noljo.nolzo.seat.entity.Seat;
import com.noljo.nolzo.seat.entity.SeatStatus;
import com.noljo.nolzo.seat.application.port.out.SeatPersistencePort;
import com.noljo.nolzo.seat.application.port.out.SeatHoldPort;
import com.noljo.nolzo.support.annotation.RedisIntegrationTest;
import com.noljo.nolzo.support.fixture.EventFixture;
import com.noljo.nolzo.support.fixture.MemberFixture;
import com.noljo.nolzo.support.fixture.PaymentFixture;
import com.noljo.nolzo.support.fixture.ReservationFixture;
import com.noljo.nolzo.support.fixture.ScheduleFixture;
import com.noljo.nolzo.support.fixture.SeatFixture;
import com.noljo.nolzo.support.fixture.TicketFixture;
import com.noljo.nolzo.ticket.entity.Ticket;
import com.noljo.nolzo.ticket.application.port.out.TicketPersistencePort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.Duration;
import java.util.List;

@RedisIntegrationTest
public class PaymentServiceTest {
    @Autowired
    private MemberPersistencePort memberPersistencePort;
    @Autowired
    private TicketPersistencePort ticketPersistencePort;
    @Autowired
    private ReservationPersistencePort reservationPersistencePort;
    @Autowired
    private SeatPersistencePort seatPersistencePort;
    @Autowired
    private EventPersistencePort eventPersistencePort;
    @Autowired
    private SchedulePersistencePort schedulePersistencePort;
    @Autowired
    private PaymentPersistencePort paymentPersistencePort;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private SeatHoldPort seatHoldPort;

    @Test
    void 예약과_유저를_통해_결제를_할_수_있다() {
        Member member = MemberFixture.회원();
        memberPersistencePort.save(member);

        Reservation reservation = ReservationFixture.예약(member);
        reservationPersistencePort.save(reservation);

        paymentPersistencePort.save(PaymentFixture.신용카드(member, reservation));
        assertThat(paymentPersistencePort.findAll()).hasSize(1);
    }

    @Test
    void 결제_취소_시_객체는_생성되지_않는다() {
        Member member = MemberFixture.회원();
        memberPersistencePort.save(member);

        Reservation reservation = ReservationFixture.예약(member);
        reservationPersistencePort.save(reservation);
        PaymentRequest request = new PaymentRequest(reservation.getId(), PaymentMethod.CASH,
                "CANCELED");
        paymentService.create(member.getId(), request);

        assertThat(paymentPersistencePort.findAll()).hasSize(0);
        assertThat(reservationPersistencePort.findAll()).hasSize(0);
    }

    @Test
    void 결제_취소_시_예약과_티켓은_생성되지_않는다() {
        Member member = MemberFixture.회원();
        memberPersistencePort.save(member);

        Event event = EventFixture.캣츠();
        eventPersistencePort.save(event);

        Schedule schedule = ScheduleFixture.공연_스케쥴(event);
        schedulePersistencePort.save(schedule);

        Seat seat = SeatFixture.일반좌석(schedule);
        seatPersistencePort.save(seat);

        Reservation reservation = ReservationFixture.예약(member);
        reservationPersistencePort.save(reservation);

        Ticket ticket = TicketFixture.미사용티켓(reservation, seat);
        ticketPersistencePort.save(ticket);

        PaymentRequest request = new PaymentRequest(reservation.getId(), PaymentMethod.CASH,
                "CANCELED");
        paymentService.create(member.getId(), request);

        assertThat(reservationPersistencePort.findAll()).hasSize(0);
        assertThat(ticketPersistencePort.findAll()).hasSize(0);
    }

    @Test
    void 결제_성공_시_좌석의_상태는_예약됨으로_변경된다() {
        Member member = MemberFixture.회원();
        memberPersistencePort.save(member);

        Event event = EventFixture.캣츠();
        eventPersistencePort.save(event);

        Schedule schedule = ScheduleFixture.공연_스케쥴(event);
        schedulePersistencePort.save(schedule);

        Seat seat = SeatFixture.일반좌석(schedule);
        seatPersistencePort.save(seat);

        Reservation reservation = ReservationFixture.예약(member);
        reservationPersistencePort.save(reservation);

        Ticket ticket = TicketFixture.미사용티켓(reservation, seat);
        ticketPersistencePort.save(ticket);

        PaymentRequest request = new PaymentRequest(reservation.getId(), PaymentMethod.CASH,
                "SUCCESS");
        paymentService.create(member.getId(), request);

        assertThat(seatPersistencePort.findAll().get(0).getStatus()).isEqualTo(SeatStatus.RESERVED);
    }

    @Test
    void 결제가_완료되면_Redis_좌석_선점을_해제한다() {
        Member member = memberPersistencePort.save(MemberFixture.회원());
        Event event = eventPersistencePort.save(EventFixture.캣츠());
        Schedule schedule = schedulePersistencePort.save(ScheduleFixture.공연_스케쥴(event));
        Seat seat = seatPersistencePort.save(SeatFixture.일반좌석(schedule));
        String idempotencyKey = "payment-hold-test";
        Reservation reservation = reservationPersistencePort.save(new Reservation(
                ReservationStatus.PENDING,
                seat.getPrice(),
                "NOLZO-TEST",
                member,
                idempotencyKey
        ));
        ticketPersistencePort.save(TicketFixture.미사용티켓(reservation, seat));
        String owner = member.getId() + ":" + idempotencyKey;
        assertThat(seatHoldPort.tryHold(List.of(seat.getId()), owner, Duration.ofMinutes(5))).isTrue();

        paymentService.create(member.getId(), new PaymentRequest(
                reservation.getId(),
                PaymentMethod.CASH,
                "SUCCESS"
        ));

        assertThat(seatHoldPort.tryHold(
                List.of(seat.getId()),
                "another-owner",
                Duration.ofMinutes(1)
        )).isTrue();
    }
}
