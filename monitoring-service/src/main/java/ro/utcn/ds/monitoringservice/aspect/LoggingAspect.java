package ro.utcn.ds.monitoringservice.aspect;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

@Slf4j
@Aspect
@Component
public class LoggingAspect {
    @Pointcut("execution(public * ro.utcn.ds.monitoringservice.controller..*(..))")
    public void controllerMethods() {
    }

    @Around("controllerMethods()")
    public Object logControllerCall(ProceedingJoinPoint joinPoint) throws Throwable {
        String operation = joinPoint.getSignature().toShortString();
        String endpoint = getEndpoint();
        long startTime = System.nanoTime();
        log.info("REQUEST endpoint={} operation={}", endpoint, operation);

        try {
            Object result = joinPoint.proceed();
            log.info("RESPONSE endpoint={} operation={} durationMs={}",
                    endpoint, operation, elapsedMillis(startTime));
            return result;
        } catch (Throwable exception) {
            log.warn("REQUEST_FAILED endpoint={} operation={} durationMs={} exception={}",
                    endpoint, operation, elapsedMillis(startTime),
                    exception.getClass().getSimpleName());
            throw exception;
        }
    }

    private String getEndpoint() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getMethod() + " " + request.getRequestURI();
        }
        return "N/A";
    }

    private long elapsedMillis(long startTime) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
    }
}
