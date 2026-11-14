package kr.ac.siheung.tourpass;

import java.io.IOException;
import java.util.Set;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import kr.ac.siheung.tourpass.filter.SecurityFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.boot.webmvc.autoconfigure.WebMvcRegistrations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.UrlHandlerFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootApplication(proxyBeanMethods = false)
public class TourpassApplication extends SpringBootServletInitializer {
    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(TourpassApplication.class);
    }

    @Bean
    public FilterRegistrationBean<SecurityFilter> securityFilter() {
        var registration = new FilterRegistrationBean<>(new SecurityFilter());
        registration.addUrlPatterns("/*");
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        registration.setOrder(0);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<UrlHandlerFilter> trailingSlashFilter() {
        // UrlHandlerFilter matches the full request URI (including context path), while the URL pattern scopes it to /api/v1/*.
        var filter = UrlHandlerFilter.trailingSlashHandler("/**").wrapRequest().build();
        var registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/api/v1/*");
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        registration.setOrder(1);
        return registration;
    }

    @Bean
    public WebMvcRegistrations apiOptionsRouting() {
        return new WebMvcRegistrations() {
            @Override
            public RequestMappingHandlerMapping getRequestMappingHandlerMapping() {
                return new RequestMappingHandlerMapping() {
                    @Override
                    protected HandlerMethod handleNoMatch(Set<RequestMappingInfo> infos, String lookupPath, HttpServletRequest request) throws ServletException {
                        if (SecurityFilter.isApiPath(request.getServletPath()) && HttpMethod.OPTIONS.matches(request.getMethod())) {
                            // Force HttpRequestMethodNotSupportedException so ApiExceptionHandler runs auth before returning 204 + Allow.
                            var probe = new HttpServletRequestWrapper(request) {
                                @Override
                                public String getMethod() {
                                    return "TRACE";
                                }
                            };
                            return super.handleNoMatch(infos, lookupPath, probe);
                        }
                        return super.handleNoMatch(infos, lookupPath, request);
                    }
                };
            }
        };
    }

    // External Tomcat owns its connectors and does not load the embedded server runtime.
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(WebServerFactoryCustomizer.class)
    static class EmbeddedTomcatConfiguration {
        @Bean
        WebServerFactoryCustomizer<TomcatServletWebServerFactory> traceDispatch() {
            // Let the API compute Allow for the matched resource instead of Tomcat's servlet-wide list.
            return factory -> factory.addConnectorCustomizers(connector -> connector.setAllowTrace(true));
        }
    }

    @Bean
    public DispatcherServlet dispatcherServlet(WebMvcProperties properties) {
        var dispatcher = new DispatcherServlet() {
            @Override
            protected void doTrace(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
                // Dispatch API TRACE to its method check and omit HttpServlet's request echo.
                if (SecurityFilter.isApiPath(request.getServletPath())) {
                    processRequest(request, response);
                } else {
                    response.setStatus(HttpServletResponse.SC_NOT_IMPLEMENTED);
                }
            }
        };
        dispatcher.setDispatchOptionsRequest(properties.isDispatchOptionsRequest());
        dispatcher.setPublishEvents(properties.isPublishRequestHandledEvents());
        dispatcher.setEnableLoggingRequestDetails(properties.isLogRequestDetails());
        return dispatcher;
    }

    public static void main(String[] args) {
        SpringApplication.run(TourpassApplication.class, args);
    }
}
