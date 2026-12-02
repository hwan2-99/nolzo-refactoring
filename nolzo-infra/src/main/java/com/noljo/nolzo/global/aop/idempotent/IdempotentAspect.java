package com.noljo.nolzo.global.aop.idempotent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.global.idempotency.IdempotencyHashGenerator;
import java.lang.reflect.InvocationTargetException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class IdempotentAspect {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Around("@annotation(com.noljo.nolzo.global.aop.idempotent.Idempotent)")
    public Object checkIdempotency(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Idempotent annotation = signature.getMethod().getAnnotation(Idempotent.class);
        String idempotencyKey = AspectUtils.parseKey(
                signature,
                joinPoint,
                annotation.key(),
                annotation.prefix()
        );
        String requestHash = createRequestHash(signature, joinPoint, annotation);

        Boolean acquired;
        try {
            acquired = redisTemplate.opsForValue().setIfAbsent(
                    idempotencyKey,
                    serialize(IdempotencyEntry.processing(requestHash)),
                    annotation.expiration(),
                    annotation.timeUnit()
            );
        } catch (RuntimeException exception) {
            log.warn("Redis 멱등성 저장소를 사용할 수 없어 DB 안전장치로 진행합니다. key={}",
                    idempotencyKey, exception);
            return joinPoint.proceed();
        }

        if (!Boolean.TRUE.equals(acquired)) {
            return handleExistingEntry(joinPoint, signature, annotation, idempotencyKey, requestHash);
        }

        try {
            Object result = joinPoint.proceed();
            cacheSucceededResponse(annotation, idempotencyKey, requestHash, result);
            return result;
        } catch (Throwable throwable) {
            deleteSafely(idempotencyKey);
            throw throwable;
        }
    }

    private Object handleExistingEntry(
            ProceedingJoinPoint joinPoint,
            MethodSignature signature,
            Idempotent annotation,
            String idempotencyKey,
            String requestHash
    ) throws Throwable {
        String cachedValue;
        try {
            cachedValue = redisTemplate.opsForValue().get(idempotencyKey);
        } catch (DataAccessException exception) {
            log.warn("Redis 멱등성 조회에 실패해 DB 안전장치로 진행합니다. key={}",
                    idempotencyKey, exception);
            return joinPoint.proceed();
        }

        if (cachedValue == null) {
            return joinPoint.proceed();
        }

        IdempotencyEntry entry;
        try {
            entry = deserialize(cachedValue);
        } catch (RuntimeException exception) {
            log.warn("Redis 멱등성 상태를 읽을 수 없어 DB 안전장치로 진행합니다. key={}",
                    idempotencyKey, exception);
            deleteSafely(idempotencyKey);
            return joinPoint.proceed();
        }
        if (!requestHash.equals(entry.requestHash())) {
            throw createDuplicateException(
                    annotation,
                    "동일한 Idempotency-Key를 다른 요청에 사용할 수 없습니다. key=" + idempotencyKey
            );
        }

        if (entry.status() == IdempotencyStatus.SUCCEEDED && entry.response() != null) {
            JavaType returnType = objectMapper.getTypeFactory()
                    .constructType(signature.getMethod().getGenericReturnType());
            return objectMapper.convertValue(entry.response(), returnType);
        }

        throw createDuplicateException(
                annotation,
                "동일한 요청이 처리 중입니다. key=" + idempotencyKey
        );
    }

    private String createRequestHash(
            MethodSignature signature,
            ProceedingJoinPoint joinPoint,
            Idempotent annotation
    ) {
        Object requestIdentity = annotation.request().isBlank()
                ? joinPoint.getArgs()
                : AspectUtils.parseExpression(signature, joinPoint, annotation.request());
        try {
            return IdempotencyHashGenerator.sha256(objectMapper.writeValueAsString(requestIdentity));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("멱등 요청 해시 생성에 실패했습니다.", exception);
        }
    }

    private void cacheSucceededResponse(
            Idempotent annotation,
            String idempotencyKey,
            String requestHash,
            Object result
    ) {
        try {
            IdempotencyEntry entry = IdempotencyEntry.succeeded(
                    requestHash,
                    objectMapper.valueToTree(result)
            );
            redisTemplate.opsForValue().set(
                    idempotencyKey,
                    serialize(entry),
                    annotation.expiration(),
                    annotation.timeUnit()
            );
        } catch (RuntimeException exception) {
            log.warn("성공 응답을 Redis에 저장하지 못했습니다. DB에서 복구할 수 있습니다. key={}",
                    idempotencyKey, exception);
        }
    }

    private String serialize(IdempotencyEntry entry) {
        try {
            return objectMapper.writeValueAsString(entry);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("멱등성 상태 직렬화에 실패했습니다.", exception);
        }
    }

    private IdempotencyEntry deserialize(String value) {
        try {
            return objectMapper.readValue(value, IdempotencyEntry.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("멱등성 상태 역직렬화에 실패했습니다.", exception);
        }
    }

    private RuntimeException createDuplicateException(Idempotent annotation, String message) {
        Class<? extends RuntimeException> exceptionType = annotation.exceptionOnDuplicate();
        try {
            return exceptionType.getConstructor(String.class).newInstance(message);
        } catch (NoSuchMethodException exception) {
            try {
                return exceptionType.getConstructor().newInstance();
            } catch (InstantiationException | IllegalAccessException |
                     InvocationTargetException | NoSuchMethodException reflectionException) {
                throw new IllegalStateException("중복 요청 예외를 생성할 수 없습니다.", reflectionException);
            }
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException exception) {
            throw new IllegalStateException("중복 요청 예외를 생성할 수 없습니다.", exception);
        }
    }

    private void deleteSafely(String idempotencyKey) {
        try {
            redisTemplate.delete(idempotencyKey);
        } catch (DataAccessException exception) {
            log.warn("실패한 요청의 Redis 멱등성 키를 삭제하지 못했습니다. key={}",
                    idempotencyKey, exception);
        }
    }
}
