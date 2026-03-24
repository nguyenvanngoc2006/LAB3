package JAVA6.LAB3;

import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.savedrequest.DefaultSavedRequest;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true) // Của Bài 2
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    // Kế thừa từ Lab 2.1: Quản lý user trong bộ nhớ
    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder pe) {
        String password = pe.encode("123");
        UserDetails user1 = User.withUsername("user@gmail.com").password(password).roles("USER").build();
        UserDetails user2 = User.withUsername("admin@gmail.com").password(password).roles("ADMIN").build();
        return new InMemoryUserDetailsManager(user1, user2);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Bỏ cấu hình mặc định CSRF và CORS
        http.csrf(csrf -> csrf.disable()).cors(cors -> cors.disable());

        // BÀI 2: Cho phép truy cập tất cả để @PreAuthorize hoạt động
        http.authorizeHttpRequests(req -> {
            req.anyRequest().permitAll();
        });

        // Cấu hình form đăng nhập thông thường
        http.formLogin(config -> {
            config.loginPage("/login/form");
            config.loginProcessingUrl("/login/check");
            config.defaultSuccessUrl("/login/success");
            config.failureUrl("/login/failure");
            config.permitAll();
        });

        // BÀI 1: Cấu hình đăng nhập từ mạng xã hội Google
        http.oauth2Login(login -> {
            login.loginPage("/login/form");
            login.permitAll();

            // SỬA LỖI Ở ĐÂY: Dùng Repository chuyên dụng của Spring Boot 3 để lưu Session
            login.successHandler((request, response, authentication) -> {
                try {
                    // 1. Đọc thông tin người dùng an toàn
                    org.springframework.security.oauth2.core.user.OAuth2User user =
                            (org.springframework.security.oauth2.core.user.OAuth2User) authentication.getPrincipal();

                    String username = user.getAttribute("email");
                    if (username == null) {
                        username = user.getName(); // Đề phòng trường hợp Google không trả về email
                    }
                    String role = "OAUTH";

                    // 2. Tạo đối tượng Authentication mới
                    UserDetails newUser = User.withUsername(username).password("{noop}").roles(role).build();
                    Authentication newauth = new UsernamePasswordAuthenticationToken(newUser, null, newUser.getAuthorities());

                    // 3. FIX LỖI TẬN GỐC CHO SPRING BOOT 3: Lưu Context bằng Repository
                    SecurityContext context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(newauth);
                    SecurityContextHolder.setContext(context);

                    SecurityContextRepository repo = new HttpSessionSecurityContextRepository();
                    repo.saveContext(context, request, response);

                    // 4. Chuyển hướng
                    HttpSession session = request.getSession();
                    String attr = "SPRING_SECURITY_SAVED_REQUEST";
                    DefaultSavedRequest req = (DefaultSavedRequest) session.getAttribute(attr);
                    String redirectUrl = (req == null) ? "/" : req.getRedirectUrl();

                    response.sendRedirect(redirectUrl);

                } catch (Exception e) {
                    System.err.println("===== LỖI XỬ LÝ ĐĂNG NHẬP GOOGLE =====");
                    e.printStackTrace();
                    response.sendRedirect("/login/form?error");
                }
            });
        });

        // Xử lý từ chối truy cập (Access Denied)
        http.exceptionHandling(config -> config.accessDeniedPage("/access-denied"));

        http.logout(config -> {
            config.logoutUrl("/logout");
            config.logoutSuccessUrl("/login/exit");
            config.clearAuthentication(true);
            config.invalidateHttpSession(true);
        });

        return http.build();
    }
}