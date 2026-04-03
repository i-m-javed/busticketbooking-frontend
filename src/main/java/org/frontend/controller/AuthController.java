package org.frontend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.http.HttpSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private static final String TOKEN = "token";
    private static final String ERROR = "error";
    private static final String REDIRECT_LOGIN = "redirect:/login";

    private final RestTemplate restTemplate;

    public AuthController(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @GetMapping({"/","/home"})
    public String home() {
        return "home";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }


    @PostMapping("/login")
    public String login(@RequestParam String email,
                        @RequestParam String password,
                        Model model,
                        HttpSession session) {

        String url = "http://localhost:8085/api/auth/login";

        Map<String, String> request = new HashMap<>();
        request.put("email", email);
        request.put("password", password);

        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(request),
                    new ParameterizedTypeReference<Map<String, Object>>() {});

            Map<String, Object> body = response.getBody();
            if (body == null) {
                model.addAttribute(ERROR, "Empty response from server");
                return "login";
            }
            session.setAttribute(TOKEN, (String) body.get(TOKEN));
            session.setAttribute("email", email);
            return "redirect:/dashboard";

        } catch (Exception e) {
            model.addAttribute(ERROR, "Invalid credentials");
            return "login";
        }
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model, HttpSession session) {
        if (session.getAttribute(TOKEN) == null) {
            return REDIRECT_LOGIN;
        }

        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    "http://localhost:8085/api/dashboard",
                    HttpMethod.GET,
                    buildAuthEntity(session),
                    new ParameterizedTypeReference<Map<String, Object>>() {});

            Map<String, Object> body = response.getBody();
            if (body == null) {
                model.addAttribute(ERROR, "Empty response from server");
                return "dashboard";
            }
            model.addAttribute("name", body.get("name"));
            model.addAttribute("features", body.get("features"));
            return "dashboard";

        } catch (Exception e) {
            session.invalidate();
            return REDIRECT_LOGIN;
        }
    }


    @GetMapping("/bookings")
    public String bookings(HttpSession session, Model model) {
        if (session.getAttribute(TOKEN) == null) return REDIRECT_LOGIN;
        try {
            ResponseEntity<List<Object>> res = restTemplate.exchange(
                    "http://localhost:8085/api/bookings/", HttpMethod.GET,
                    buildAuthEntity(session),
                    new ParameterizedTypeReference<List<Object>>() {});
            List<Object> body = res.getBody();
            model.addAttribute("bookings", body != null ? body : List.of());
        } catch (Exception e) {
            model.addAttribute(ERROR, e.getMessage());
        }
        return "bookings";
    }

    @GetMapping("/reviews")
    public String reviews(@RequestParam Long customerId, HttpSession session, Model model) {
        if (session.getAttribute(TOKEN) == null) return REDIRECT_LOGIN;
        try {
            ResponseEntity<List<Object>> res = restTemplate.exchange(
                    "http://localhost:8085/api/trips/customer/" + customerId + "/reviews",
                    HttpMethod.GET, buildAuthEntity(session),
                    new ParameterizedTypeReference<List<Object>>() {});
            List<Object> body = res.getBody();
            model.addAttribute("reviews", body != null ? body : List.of());
            model.addAttribute("customerId", customerId);
        } catch (Exception e) {
            model.addAttribute(ERROR, e.getMessage());
        }
        return "reviews";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return REDIRECT_LOGIN;
    }

    @GetMapping("/api-view")
    public String apiView(
            @RequestParam("endpoint") String endpoint,
            @RequestParam(value = "title", defaultValue = "API Response") String title,
            Model model,
            HttpSession session) {

        model.addAttribute("title", title);
        model.addAttribute("endpoint", endpoint);

        try {
            String baseUrl = "http://localhost:8085";
            log.info("Making API call to: {}", baseUrl + endpoint);

            ResponseEntity<Object> response = restTemplate.exchange(
                    baseUrl + endpoint,
                    HttpMethod.GET,
                    buildAuthEntity(session),
                    Object.class
            );

            Object body = response.getBody();
            List<Map<String, Object>> rows = new ArrayList<>();
            List<String> headers = new ArrayList<>();

            if (body instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Map<String, Object> flatRow = new HashMap<>();
                        flattenMap("", map, flatRow);
                        rows.add(flatRow);
                    } else {
                        rows.add(Map.of("value", item));
                    }
                }
            } else if (body instanceof Map<?, ?> map) {
                Map<String, Object> flatRow = new HashMap<>();
                flattenMap("", map, flatRow);
                rows.add(flatRow);
            } else if (body != null) {
                rows.add(Map.of("value", body));
            }

            for (Map<String, Object> row : rows) {
                for (String key : row.keySet()) {
                    if (!headers.contains(key)) {
                        headers.add(key);
                    }
                }
            }

            // Build display-safe table cells in Java.
            List<List<String>> tableRows = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                List<String> cells = new ArrayList<>();
                for (String h : headers) {
                    Object value = row.get(h);
                    cells.add(value == null ? "" : String.valueOf(value));
                }
                tableRows.add(cells);
            }

            model.addAttribute("headers", headers);
            model.addAttribute("rows", rows);
            model.addAttribute("tableRows", tableRows);

        } catch (Exception e) {
            model.addAttribute(ERROR, e.getMessage());
            model.addAttribute("headers", List.of());
            model.addAttribute("rows", List.of());
            model.addAttribute("tableRows", List.of());
        }

        return "api-view";
    }



    private HttpEntity<Void> buildAuthEntity(HttpSession session) {
        HttpHeaders headers = new HttpHeaders();
        String token = (String) session.getAttribute(TOKEN);
        if (token != null && !token.isBlank()) {
            headers.set("Authorization", "Bearer " + token);
        }
        return new HttpEntity<>(headers);
    }

    private void flattenMap(String prefix, Map<?, ?> source, Map<String, Object> target) {
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = prefix.isEmpty()
                    ? String.valueOf(entry.getKey())
                    : prefix + "." + entry.getKey();

            Object value = entry.getValue();

            if (value instanceof Map<?, ?> nestedMap) {
                flattenMap(key, nestedMap, target);
            } else if (value instanceof List<?> list) {
                target.put(key, list.toString());
            } else {
                target.put(key, value);
            }
        }
    }

}

