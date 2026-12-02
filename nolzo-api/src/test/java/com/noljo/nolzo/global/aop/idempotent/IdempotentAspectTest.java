package com.noljo.nolzo.global.aop.idempotent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.global.error.exception.DuplicateRequestException;
import com.noljo.nolzo.global.idempotency.IdempotencyHashGenerator;
import com.noljo.nolzo.reservation.dto.ReservationResponse;
import com.noljo.nolzo.reservation.entity.ReservationStatus;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class IdempotentAspectTest {

    private static final String REDIS_KEY = "idempotency:reservation:1:key-1";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private MethodSignature signature;

    private ObjectMapper objectMapper;
    private IdempotentAspect aspect;
    private TestRequest request;

    @BeforeEach
    void setUp() throws Exception {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        aspect = new IdempotentAspect(redisTemplate, objectMapper);
        request = new TestRequest("event-1|1,2");

        Method method = TestTarget.class.getMethod(
                "create",
                Long.class,
                TestRequest.class,
                String.class
        );
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[]{1L, request, "key-1"});
        when(signature.getMethod()).thenReturn(method);
        when(signature.getParameterNames()).thenReturn(new String[]{"memberId", "request", "idemKey"});
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void 최초_요청은_processing을_선점하고_성공_응답을_저장한다() throws Throwable {
        ReservationResponse response = createResponse();
        when(valueOperations.setIfAbsent(
                eq(REDIS_KEY), anyString(), eq(5L), eq(TimeUnit.MINUTES)
        )).thenReturn(true);
        when(joinPoint.proceed()).thenReturn(response);

        Object result = aspect.checkIdempotency(joinPoint);

        assertThat(result).isEqualTo(response);
        verify(valueOperations).set(
                eq(REDIS_KEY), anyString(), eq(5L), eq(TimeUnit.MINUTES)
        );
    }

    @Test
    void 완료된_요청은_비즈니스_로직을_실행하지_않고_기존_응답을_반환한다() throws Throwable {
        ReservationResponse response = createResponse();
        when(valueOperations.setIfAbsent(
                eq(REDIS_KEY), anyString(), eq(5L), eq(TimeUnit.MINUTES)
        )).thenReturn(false);
        when(valueOperations.get(REDIS_KEY)).thenReturn(succeededEntry(response, request.fingerprint()));

        Object result = aspect.checkIdempotency(joinPoint);

        assertThat(result).isEqualTo(response);
        verify(joinPoint, never()).proceed();
    }

    @Test
    void Redis가_중단되어도_DB_로직을_실행한다() throws Throwable {
        ReservationResponse response = createResponse();
        when(valueOperations.setIfAbsent(
                eq(REDIS_KEY), anyString(), eq(5L), eq(TimeUnit.MINUTES)
        )).thenThrow(new RedisConnectionFailureException("redis unavailable"));
        when(joinPoint.proceed()).thenReturn(response);

        Object result = aspect.checkIdempotency(joinPoint);

        assertThat(result).isEqualTo(response);
        verify(joinPoint).proceed();
    }

    @Test
    void 같은_키를_다른_요청에_사용하면_거부한다() throws Exception {
        when(valueOperations.setIfAbsent(
                eq(REDIS_KEY), anyString(), eq(5L), eq(TimeUnit.MINUTES)
        )).thenReturn(false);
        when(valueOperations.get(REDIS_KEY)).thenReturn(succeededEntry(createResponse(), "other-request"));

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(DuplicateRequestException.class)
                .hasMessageContaining("다른 요청");
    }

    private String succeededEntry(ReservationResponse response, String fingerprint) throws Exception {
        String requestHash = IdempotencyHashGenerator.sha256(
                objectMapper.writeValueAsString(fingerprint)
        );
        return objectMapper.writeValueAsString(new IdempotencyEntry(
                IdempotencyStatus.SUCCEEDED,
                requestHash,
                objectMapper.valueToTree(response)
        ));
    }

    private ReservationResponse createResponse() {
        return new ReservationResponse(1L, ReservationStatus.PENDING, 10000, "NOLZO2600001");
    }

    record TestRequest(String fingerprint) {
    }

    static class TestTarget {

        @Idempotent(
                prefix = "idempotency:reservation:",
                key = "#memberId + ':' + #idemKey",
                request = "#request.fingerprint()"
        )
        public ReservationResponse create(Long memberId, TestRequest request, String idemKey) {
            return null;
        }
    }
}
