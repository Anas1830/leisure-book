package com.leisurebook.order;

import com.leisurebook.catalog.Slot;
import com.leisurebook.catalog.SlotService;
import com.leisurebook.common.ApiException;
import com.leisurebook.common.AppProperties;
import com.leisurebook.common.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

@Service
public class OrderService {

    private static final String REFERENCE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int REFERENCE_LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final SlotService slotService;
    private final AppProperties appProperties;

    public OrderService(OrderRepository orderRepository,
                        OrderStatusHistoryRepository historyRepository,
                        SlotService slotService,
                        AppProperties appProperties) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.slotService = slotService;
        this.appProperties = appProperties;
    }

    // A05. One transaction: if any slot fails, the holds that already worked are rolled back (rule R3)
    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        List<CreateOrderRequest.Item> items = sortedBySlotId(request.items());

        Instant expiresAt = Instant.now().truncatedTo(ChronoUnit.SECONDS)
                .plus(Duration.ofMinutes(appProperties.orderPayMinutes()));
        Order order = new Order(newReference(), userId, expiresAt);

        for (CreateOrderRequest.Item item : items) {
            Slot slot = slotService.getSlot(item.slotId());          // 404 if the slot does not exist
            checkQuantity(slot, item.quantity());                     // 422 QUANTITY_INVALID
            hold(slot, item.quantity());                              // 409 SLOT_FULL / 422 SLOT_NOT_BOOKABLE
            // Rule R6: the price comes from the activity, never from the client
            order.addItem(new OrderItem(slot, item.quantity(), slot.getActivity().getPrice()));
        }

        orderRepository.save(order); // INSERT orders + INSERT order_items (cascade)
        historyRepository.save(new OrderStatusHistory(order, null, OrderStatus.PENDING_PAYMENT, "user:" + userId, null));

        return OrderResponse.from(order, appProperties.timezone(), appProperties.currency());
    }

    // A06. Rule R7: another user's order gives the same 404 as an order that does not exist
    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long userId, String reference) {
        Order order = orderRepository.findByReferenceAndUserId(reference, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order " + reference + " not found."));
        return OrderResponse.from(order, appProperties.timezone(), appProperties.currency());
    }

    // A07. Newest first
    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> getMyOrders(Long userId, int page, int size) {
        return PageResponse.from(orderRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size))
                .map(OrderSummaryResponse::from));
    }

    // Rule R2: no duplicate slotId. Sorting makes every request lock slot rows in the same order (no deadlock).
    private List<CreateOrderRequest.Item> sortedBySlotId(List<CreateOrderRequest.Item> items) {
        long distinctSlots = items.stream().map(CreateOrderRequest.Item::slotId).distinct().count();
        if (distinctSlots != items.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Each slotId can appear only once.");
        }
        return items.stream().sorted(Comparator.comparing(CreateOrderRequest.Item::slotId)).toList();
    }

    // Rule R2: quantity between 1 and the activity's max_per_booking
    private void checkQuantity(Slot slot, int quantity) {
        int max = slot.getActivity().getMaxPerBooking();
        if (quantity < 1 || quantity > max) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "QUANTITY_INVALID",
                    "Quantity for slot " + slot.getId() + " must be between 1 and " + max + ".");
        }
    }

    // tryHold returned 0: find out why (rule R1)
    private void hold(Slot slot, int quantity) {
        if (slotService.tryHold(slot.getId(), quantity)) {
            return;
        }
        if (!slot.getStartsAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SLOT_NOT_BOOKABLE",
                    "Slot " + slot.getId() + " has already started.");
        }
        throw new ApiException(HttpStatus.CONFLICT, "SLOT_FULL",
                "Slot " + slot.getId() + " does not have enough free spots for quantity " + quantity + ".");
    }

    // 10 random characters, for example K7Q2M9XA4D. SecureRandom: the next code cannot be guessed.
    private String newReference() {
        StringBuilder reference = new StringBuilder(REFERENCE_LENGTH);
        for (int i = 0; i < REFERENCE_LENGTH; i++) {
            reference.append(REFERENCE_CHARS.charAt(RANDOM.nextInt(REFERENCE_CHARS.length())));
        }
        return reference.toString();
    }
}
