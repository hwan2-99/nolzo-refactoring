package com.noljo.nolzo.reservation.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.noljo.nolzo.member.entity.Member;
import com.noljo.nolzo.member.repository.MemberRepository;
import com.noljo.nolzo.reservation.entity.Reservation;
import com.noljo.nolzo.reservation.entity.ReservationStatus;
import com.noljo.nolzo.support.fixture.MemberFixture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
class ReservationIdempotencyRepositoryTest {

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Test
    void 서로_다른_회원은_같은_idempotencyKey를_사용할_수_있다() {
        Member firstMember = memberRepository.save(MemberFixture.회원());
        Member secondMember = memberRepository.save(MemberFixture.회투());
        String idempotencyKey = "same-key";

        Reservation first = reservationRepository.saveAndFlush(createReservation(
                firstMember,
                idempotencyKey,
                "first-request-hash"
        ));
        Reservation second = reservationRepository.saveAndFlush(createReservation(
                secondMember,
                idempotencyKey,
                "second-request-hash"
        ));

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(reservationRepository.findByMemberIdAndIdempotencyKey(
                firstMember.getId(),
                idempotencyKey
        )).contains(first);
        assertThat(reservationRepository.findByMemberIdAndIdempotencyKey(
                secondMember.getId(),
                idempotencyKey
        )).contains(second);
    }

    @Test
    void 같은_회원과_idempotencyKey로는_예약을_두_번_생성할_수_없다() {
        Member member = memberRepository.save(MemberFixture.회원());
        String idempotencyKey = "same-key";
        reservationRepository.saveAndFlush(createReservation(
                member,
                idempotencyKey,
                "same-request-hash"
        ));

        assertThatThrownBy(() -> reservationRepository.saveAndFlush(createReservation(
                member,
                idempotencyKey,
                "same-request-hash"
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }

    private Reservation createReservation(Member member, String idempotencyKey, String requestHash) {
        return new Reservation(
                ReservationStatus.PENDING,
                10000,
                "NOLZO-" + member.getEmail(),
                member,
                idempotencyKey,
                requestHash
        );
    }
}
