package com.meowpay.controller;

import com.meowpay.dto.response.ActivityItem;
import com.meowpay.service.ActivityService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ActivityController {

    private static final String DEFAULT_LIMIT = "20";
    private static final int MAX_LIMIT = 100;

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    /** Transfers (sent, received, declined), top-ups and withdrawals for one cat, newest first. */
    @GetMapping("/api/cats/{catId}/activity")
    public List<ActivityItem> activity(
            @PathVariable long catId,
            @RequestParam(defaultValue = DEFAULT_LIMIT) @Min(1) @Max(MAX_LIMIT) int limit) {
        return activityService.activity(catId, limit);
    }
}
