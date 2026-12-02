package com.noljo.nolzo.global.aop.idempotent;

import java.util.Optional;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

public class AspectUtils {

    public static String parseKey(
            MethodSignature signature,
            ProceedingJoinPoint proceedingJoinPoint,
            String keyExpression,
            String prefix
    ) {
        Object parsed = parseExpression(signature, proceedingJoinPoint, keyExpression);

        return Optional.ofNullable(parsed)
                .map(i -> prefix + i)
                .orElseThrow(() -> new IllegalArgumentException("키는 null이 될 수 없습니다."));
    }

    public static Object parseExpression(
            MethodSignature signature,
            ProceedingJoinPoint proceedingJoinPoint,
            String expression
    ) {
        String[] parameterNames = signature.getParameterNames();
        Object[] args = proceedingJoinPoint.getArgs();

        var parser = new SpelExpressionParser();
        var context = new StandardEvaluationContext();

        for (int i = 0; i < parameterNames.length; i++) {
            context.setVariable(parameterNames[i], args[i]);
        }
        return parser.parseExpression(expression).getValue(context, Object.class);
    }
}
