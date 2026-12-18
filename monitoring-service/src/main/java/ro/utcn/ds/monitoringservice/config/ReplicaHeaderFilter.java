package ro.utcn.ds.monitoringservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class ReplicaHeaderFilter extends OncePerRequestFilter {
    private final String replica;

    public ReplicaHeaderFilter(@Value("${app.instance.id:monitoring-1}") String replica) {
        this.replica = replica;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("X-Monitoring-Replica", replica);
        chain.doFilter(request, response);
    }
}
