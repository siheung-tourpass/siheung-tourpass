package kr.ac.siheung.tourpass.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.regex.Pattern;
import org.springdoc.webmvc.scalar.ScalarWebMvcController;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice(assignableTypes = ScalarWebMvcController.class)
public class ScalarContentSecurityPolicy implements ResponseBodyAdvice<String> {
    private static final Pattern INITIALIZER = Pattern.compile("<script>(\\s*Scalar\\.createApiReference\\(.*?)</script>", Pattern.DOTALL);

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return method.getMethod().getName().equals("getDocs");
    }

    @Override
    public String beforeBodyWrite(String html, MethodParameter method, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        var initializer = INITIALIZER.matcher(html);
        if (initializer.find()) {
            String hash = scriptHash(initializer.group(1));
            response.getHeaders().set("Content-Security-Policy", "default-src 'self'; script-src 'self' 'sha256-" + hash
                + "'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'self'");
        }
        return html;
    }

    private static String scriptHash(String script) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(script.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
