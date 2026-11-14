package kr.ac.siheung.tourpass.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.stream.Collectors;
import kr.ac.siheung.tourpass.filter.SecurityFilter;
import kr.ac.siheung.tourpass.service.Problem;
import org.springframework.http.HttpMethod;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// Keep authorization before 404/405 and compute exact Allow headers for OPTIONS/405 on /api/v1.
@ControllerAdvice
public class ApiExceptionHandler {
    private final ApiHandler api = new ApiHandler();

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public void methodNotAllowed(HttpRequestMethodNotSupportedException e, HttpServletRequest request, HttpServletResponse response) throws Exception {
        if (!SecurityFilter.isApiPath(request.getServletPath())) throw e;
        String allowed = e.getSupportedHttpMethods() == null ? "" : e.getSupportedHttpMethods().stream()
            .map(HttpMethod::name)
            .filter(method -> !method.equals("HEAD") && !method.equals("OPTIONS"))
            .collect(Collectors.joining(","));
        api.handle(request, response, allowed, x -> { throw new Problem(405, "METHOD_NOT_ALLOWED"); });
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public void notFound(Exception e, HttpServletRequest request, HttpServletResponse response) throws Exception {
        if (!SecurityFilter.isApiPath(request.getServletPath())) throw e;
        api.handle(request, response, "", x -> { throw new Problem(404, "NOT_FOUND"); });
    }
}
