package kr.ac.siheung.tourpass.filter;
import kr.ac.siheung.tourpass.service.Problem;
import kr.ac.siheung.tourpass.service.AuthService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.web.bind.annotation.RequestMethod;
import kr.ac.siheung.tourpass.controller.ApiHandler;
import kr.ac.siheung.tourpass.controller.WebHandler;
public final class SecurityFilter implements Filter {
    /** OpenStreetMap tiles for the trip builder map; `data:` is Leaflet's blank image for removed tiles. Scripts and styles stay same-origin. */
    static final String MAP_TILES="https://tile.openstreetmap.org";
    public static boolean isApiPath(String path){return path.equals("/api/v1")||path.startsWith("/api/v1/");}
    public static String requiredRole(String path){
        if(isApiPath(path)){
            path=path.substring("/api/v1".length());
            return path.startsWith("/me/")?"VISITOR":path.startsWith("/merchant/")?"STAFF":path.startsWith("/admin/")?"ADMIN":null;
        }
        if(path.equals("/journeys")||path.startsWith("/journeys/")||path.equals("/passes")||path.startsWith("/passes/")||path.startsWith("/feedback/"))return "VISITOR";
        if(path.startsWith("/merchant/"))return "STAFF";
        if(path.equals("/admin")||path.startsWith("/admin/"))return "ADMIN";
        return null;
    }
    public void doFilter(ServletRequest req,ServletResponse res,FilterChain chain) throws IOException,ServletException {
        var r=(HttpServletRequest)req;var out=(HttpServletResponse)res;r.setCharacterEncoding("UTF-8");out.setCharacterEncoding("UTF-8");out.setHeader("X-Content-Type-Options","nosniff");out.setHeader("Referrer-Policy","no-referrer");out.setHeader("Cache-Control","no-store");out.setHeader("Content-Security-Policy","default-src 'self'; img-src 'self' data: "+MAP_TILES+"; frame-ancestors 'none'; base-uri 'none'");
        // Scalar injects styles and embeds icons; only this page gets the exception.
        if(r.getServletPath().equals("/assets/api-docs/index.html"))out.setHeader("Content-Security-Policy","default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'");
        try{
            if(isApiPath(r.getServletPath())){
                Problem.require(RequestMethod.resolve(r.getMethod())!=null,501,"METHOD_NOT_IMPLEMENTED");
            }else if(!r.getMethod().equals("TRACE")&&!r.getServletPath().startsWith("/assets/")&&!r.getServletPath().startsWith("/webjars/")){
                var session=r.getSession();if(session.getAttribute("csrf")==null)session.setAttribute("csrf",AuthService.token());
            }
            chain.doFilter(req,res);
        }catch(Problem e){if(isApiPath(r.getServletPath()))ApiHandler.error(r,out,e);else WebHandler.error(r,out,e);}
    }
    public static Map<String,Object> authorize(java.sql.Connection c,HttpServletRequest r) throws java.sql.SQLException {
        if(isApiPath(r.getServletPath()))return authorizeApi(c,r);
        var session=r.getSession();
        String id=(String)session.getAttribute("userId");String role=requiredRole(r.getServletPath());
        var user=new AuthService().current(c,id,role);r.setAttribute("user",user);
        if(!Set.of("GET","HEAD","OPTIONS").contains(r.getMethod())){
            String supplied=r.getParameter("csrf");String expected=(String)session.getAttribute("csrf");
            Problem.require(supplied!=null&&MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8)),403,"CSRF_INVALID");
        }
        return user;
    }

    private static Map<String,Object> authorizeApi(java.sql.Connection c,HttpServletRequest r) throws java.sql.SQLException {
        String authorization=r.getHeader("Authorization");Map<String,Object> user=null;
        if(authorization!=null){
            Problem.require(authorization.length()<=4096&&authorization.regionMatches(true,0,"Basic ",0,6),401,"INVALID_CREDENTIALS");
            String credentials;
            try{credentials=new String(Base64.getDecoder().decode(authorization.substring(6)),StandardCharsets.UTF_8);}
            catch(IllegalArgumentException e){throw new Problem(401,"INVALID_CREDENTIALS");}
            int colon=credentials.indexOf(':');Problem.require(colon>0,401,"INVALID_CREDENTIALS");
            try{user=new AuthService().login(c,Map.of("loginId",credentials.substring(0,colon),"password",credentials.substring(colon+1)));}
            catch(Problem e){throw new Problem(401,"INVALID_CREDENTIALS");}
            catch(Exception e){throw new Problem(500,"INTERNAL_ERROR");}
        }
        String role=requiredRole(r.getServletPath());
        user=new AuthService().current(c,user==null?null:(String)user.get("id"),role);
        // Browsers may cache Basic credentials; cross-origin forms cannot set this header.
        if(Set.of("POST","PUT","PATCH","DELETE").contains(r.getMethod()))
            Problem.require("api".equals(r.getHeader("X-CSRF-Token")),403,"CSRF_INVALID");
        r.setAttribute("user",user);return user;
    }

}
