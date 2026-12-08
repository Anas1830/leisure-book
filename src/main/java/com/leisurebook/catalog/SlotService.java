package com.leisurebook.catalog;

import com.leisurebook.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Other packages (order) call this service, never SlotRepository (CLAUDE.md §7)
@Service
public class SlotService {

    private final SlotRepository slotRepository;

    public SlotService(SlotRepository slotRepository) {
        this.slotRepository = slotRepository;
    }

    @Transactional(readOnly = true)
    public Slot getSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Slot " + slotId + " not found."));
    }

    // Joins the caller's transaction (OrderService), so a later failure rolls this back too
    @Transactional
    public boolean tryHold(Long slotId, int quantity) {
        return slotRepository.tryHold(slotId, quantity) == 1;
    }

    @Transactional
    public void release(Long slotId, int quantity) {
        slotRepository.release(slotId, quantity);
    }
}
