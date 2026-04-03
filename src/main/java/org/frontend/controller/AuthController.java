package org.frontend.controller;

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
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.http.HttpSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Controller
public class AuthController {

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
            ResponseEntity<Map> response =
                    restTemplate.postForEntity(url, request, Map.class);

            String token = (String) response.getBody().get("token");
            session.setAttribute("token", token);
            session.setAttribute("email", email);

            // 👉 next step me use karenge
            return "redirect:/dashboard";

        } catch (Exception e) {
            model.addAttribute("error", "Invalid credentials");
            return "login";
        }
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model, HttpSession session) {

        String token = (String) session.getAttribute("token");

        if (token == null) {
            return "redirect:/login";
        }

        String url = "http://localhost:8085/api/dashboard";

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + token);

            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    entity,
                    Map.class
            );

            Map<String, Object> body = response.getBody();

            model.addAttribute("name", body.get("name"));
            model.addAttribute("features", body.get("features"));

            return "dashboard";

        } catch (Exception e) {
            session.invalidate(); // token invalid ho gaya
            return "redirect:/login";
        }
    }


    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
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

            HttpHeaders requestHeaders = new HttpHeaders();
            String token = (String) session.getAttribute("token");
            if (token != null && !token.isBlank()) {
                requestHeaders.set("Authorization", "Bearer " + token);
            }

            System.out.println("Making API call to: " + baseUrl + endpoint);

            HttpEntity<Void> entity = new HttpEntity<>(requestHeaders);

            ResponseEntity<Object> response = restTemplate.exchange(
                    baseUrl + endpoint,
                    HttpMethod.GET,
                    entity,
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
            model.addAttribute("error", e.getMessage());
            model.addAttribute("headers", List.of());
            model.addAttribute("rows", List.of());
            model.addAttribute("tableRows", List.of());
        }

        return "api-view";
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

