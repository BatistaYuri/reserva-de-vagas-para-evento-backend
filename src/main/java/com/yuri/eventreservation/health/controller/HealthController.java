package com.yuri.eventreservation.health.controller;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api | default")
@RequestMapping("/api/v1/health")
public class HealthController {

	@GetMapping
	public Map<String, String> health() {
		return Map.of("status", "UP");
	}
}
