package com.vince.pos.salesrules;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pending-cost")
public class PendingCostController {

    private final PendingCostService pendingCostService;

    public PendingCostController(PendingCostService pendingCostService) {
        this.pendingCostService = pendingCostService;
    }

    @GetMapping
    public List<PendingCostDTO> getPending() {
        return pendingCostService.listPending();
    }
}