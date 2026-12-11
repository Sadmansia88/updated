package com.threadtrace.dashboard.infra.web;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.UserCfg;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * The sign-in page of the partner dashboard. With the demo data loaded it lists the configured demo accounts, so a
 * reviewer can try each role; outside the demo it lists nothing.
 */
@Controller
public class LoginController {
    public record DemoAccount(String username, String password, String role, String sees) {
    }

    private final boolean demo;
    private final TtProperties props;

    public LoginController(@Value("${threadtrace.demo-data:false}") boolean demo, TtProperties props) {
        this.demo = demo;
        this.props = props;
    }

    @GetMapping("/login")
    public String login(Model model) {
        if (demo) {
            model.addAttribute("accounts", props.users().stream().map(LoginController::describe).toList());
        }
        return "app/login";
    }

    private static DemoAccount describe(UserCfg u) {
        String role = u.role() == null ? "" : u.role().toUpperCase();
        return switch (role) {
            case "FACTORY", "ADMIN" -> new DemoAccount(u.username(), u.password(), "Factory",
                    "All lots and traces, certificate alerts");
            case "BRAND" -> new DemoAccount(u.username(), u.password(), "Brand " + u.brand(),
                    "Only this brand's lots and passports, with supplier detail");
            case "AUDITOR" -> new DemoAccount(u.username(), u.password(), "Auditor",
                    "Everything, including audit findings and confidential fields");
            default -> new DemoAccount(u.username(), u.password(), role, "");
        };
    }
}
