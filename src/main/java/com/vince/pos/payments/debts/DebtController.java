package com.vince.pos.payments.debts;

import com.vince.pos.shared.PageResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/debts")
public class DebtController {

    private final DebtService debtService;

    public DebtController(DebtService debtService) {
        this.debtService = debtService;
    }

    @GetMapping("/search")
    public PageResponse<Debt> search(@RequestParam(required = false) String month,
                                     @RequestParam(required = false, name = "q") String text,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "50") int size) {
        return debtService.search(month, text, page, size);
    }

    @GetMapping("/{id}")
    public Debt getById(@PathVariable Long id) {
        return debtService.getById(id);
    }
}