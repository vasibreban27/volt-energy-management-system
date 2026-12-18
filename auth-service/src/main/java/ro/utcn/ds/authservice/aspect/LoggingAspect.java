package ro.utcn.ds.authservice.aspect;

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

import java.util.concurrent.TimeUnit;

@Slf4j
@Aspect
@Component
public class LoggingAspect {

    @Pointcut("execution(public * ro.utcn.ds.authservice.controller..*(..))")
    public void controllerMethods() {
    }

    @Around("controllerMethods()")
    public Object logControllerCall(ProceedingJoinPoint joinPoint)
            throws Throwable {

        String operation = joinPoint.getSignature().toShortString();
        String endpoint = getEndpoint();
        long startTime = System.nanoTime();

        log.info(
                "REQUEST endpoint={} operation={}",
                endpoint,
                operation
        );

        try {
            Object result = joinPoint.proceed();

            logResponse(endpoint, operation, result, elapsedMillis(startTime));

            return result;
        } catch (Throwable exception) {
            // Exception messages can contain credentials or provider tokens.
            log.warn(
                    "REQUEST_FAILED endpoint={} operation={} durationMs={} exception={}",
                    endpoint,
                    operation,
                    elapsedMillis(startTime),
                    exception.getClass().getSimpleName()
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
                    "RESPONSE endpoint={} operation={} status={} durationMs={}",
                    endpoint,
                    operation,
                    response.getStatusCode().value(),
                    durationMs
            );
        } else {
            log.info(
                    "RESPONSE endpoint={} operation={} durationMs={}",
                    endpoint,
                    operation,
                    durationMs
            );
        }
    }

    private String getEndpoint() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {

            HttpServletRequest request = attributes.getRequest();

            // Exclude query parameters, including the Google authorization code.
            return request.getMethod() + " " + request.getRequestURI();
        }

        return "N/A";
    }

    private long elapsedMillis(long startTime) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
    }
}
