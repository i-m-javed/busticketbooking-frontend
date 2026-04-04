package org.frontend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestTemplate;

@Controller
public class AyushViewController {

    private final RestTemplate restTemplate = new RestTemplate();

    //Route-View
    @GetMapping("/route-view")
    public String routeView(@RequestParam(required = false) Integer routeId, Model model) {

        if (routeId != null) {
            String url = "http://localhost:8085/api/routes/" + routeId + "/trips";

            Map<String, Object> response =
                    new RestTemplate().getForObject(url, Map.class);

            model.addAttribute("route", response);
            model.addAttribute("trips", response != null ? response.get("trips") : List.of());
        }

        return "route";
    }

    //  AGENCY VIEW
    @GetMapping("/agency-view")
    public String agencyView(Model model) {

        String url = "http://localhost:8085/agencies/offices/resources";
        List<Map<String, Object>> offices =
                new RestTemplate().getForObject(url, List.class);

        if (offices == null) {
            offices = List.of();
        }

        model.addAttribute("offices", offices);

        return "AgencyOffice";
    }
}