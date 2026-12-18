package ro.utcn.ds.deviceservice.aspect;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

@Slf4j
@Aspect
@Component
public class LoggingAspect {

    @Pointcut(
            "execution(public * ro.utcn.ds.deviceservice.controller..*(..))"
    )
    public void controllerMethods() {
    }

    @Around("controllerMethods()")
    public Object logControllerCall(ProceedingJoinPoint joinPoint)
            throws Throwable {

        String operation = joinPoint.getSignature().toShortString();
        String endpoint = getEndpoint();
        long startTime = System.nanoTime();

        log.info(
                "REQUEST endpoint={} operation={} arguments={}",
                endpoint,
                operation,
                Arrays.deepToString(joinPoint.getArgs())
        );

        try {
            Object result = joinPoint.proceed();

            logResponse(
                    endpoint,
                    operation,
                    result,
                    elapsedMillis(startTime)
            );

            return result;
        } catch (Throwable exception) {
            log.warn(
                    "REQUEST_FAILED endpoint={} operation={} durationMs={} exception={} message={}",
                    endpoint,
                    operation,
                    elapsedMillis(startTime),
                    exception.getClass().getSimpleName(),
                    exception.getMessage()
            );

            throw exception;
        }
    }

    private void logResponse(
            String endpoint,
            String operation,
            Object result,
            long durationMs
    ) {
        if (result instanceof ResponseEntity<?> response) {
            log.info(
                    "RESPONSE endpoint={} operation={} status={} durationMs={} body={}",
                    endpoint,
                    operation,
                    response.getStatusCode().value(),
                    durationMs,
                    response.getBody()
            );
        } else {
            log.info(
                    "RESPONSE endpoint={} operation={} durationMs={} body={}",
                    endpoint,
                    operation,
                    durationMs,
                    result
            );
        }
    }

    private String getEndpoint() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {

            HttpServletRequest request = attributes.getRequest();

            return request.getMethod() + " " + request.getRequestURI();
        }

        return "N/A";
    }

    private long elapsedMillis(long startTime) {
        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime
        );
    }
}