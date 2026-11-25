package com.noljo.nolzo.event.controller;

import com.noljo.nolzo.auth.security.CustomUserDetails;
import com.noljo.nolzo.event.application.port.in.EventViewCountUseCase;
import com.noljo.nolzo.event.cache.EventEdgeCachePolicy;
import com.noljo.nolzo.event.dto.EventRequest;
import com.noljo.nolzo.event.dto.EventRecommendRequest;
import com.noljo.nolzo.event.dto.EventRecommendResponse;
import com.noljo.nolzo.event.dto.EventResponse;
import com.noljo.nolzo.event.dto.EventUpdateRequest;
import com.noljo.nolzo.event.entity.EventCategory;
import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.service.EventJsonResponseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Slice;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/event")
public class EventController {
    private final EventUseCase eventUseCase;
    private final EventViewCountUseCase eventViewCountUseCase;
    private final EventJsonResponseService eventJsonResponseService;
    private final EventEdgeCachePolicy eventEdgeCachePolicy;

    @GetMapping(params = "!category", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getAllEvents() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, eventEdgeCachePolicy.cacheControl())
                .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING)
                .contentType(MediaType.APPLICATION_JSON)
                .body(eventJsonResponseService.findAll());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<EventResponse> createEvent(@RequestPart("dto") @Valid EventRequest dto,
                                                     @RequestPart(value = "eventImage", required = false) MultipartFile eventImage) {
        return ResponseEntity.ok(eventUseCase.save(dto, eventImage));
    }

    @GetMapping
    public Slice<EventResponse> getEventsByCategory(
            @RequestParam EventCategory category,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(defaultValue = "viewCount", required = false) String condition,
            @RequestParam(required = false) Integer age
    ) {
        return eventUseCase.getEventByCategory(category, condition, page, age);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getEventDetail(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, eventEdgeCachePolicy.cacheControl())
                .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING)
                .contentType(MediaType.APPLICATION_JSON)
                .body(eventJsonResponseService.findById(id));
    }

    @PostMapping("/{id}/views")
    public ResponseEntity<Void> recordEventView(@PathVariable Long id) {
        eventViewCountUseCase.record(id);
        return ResponseEntity.accepted()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    @GetMapping("/search")
    public ResponseEntity<List<EventResponse>> getSearchEventList(@RequestParam(name = "search") String search) {
        return ResponseEntity.ok(eventUseCase.searchEventList(search));
    }

    @GetMapping("/rankings")
    public ResponseEntity<List<EventResponse>> getRankingsByCategory(@RequestParam EventCategory category) {
        return ResponseEntity.ok(eventUseCase.getTop10ByCategory(category));
    }

    @GetMapping("/popular")
    public ResponseEntity<List<EventResponse>> getTop6PopularEvents() {
        return ResponseEntity.ok(eventUseCase.getTop6PopularEvents());
    }

    @PostMapping("/recommend")
    public ResponseEntity<EventRecommendResponse> recommendEvents(
            @RequestBody @Valid EventRecommendRequest request
    ) {
        return ResponseEntity.ok(eventUseCase.recommendEvents(request));
    }

    @PatchMapping(value = "/{id}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<EventResponse> updateEvent(
            @PathVariable Long id,
            @RequestPart("dto") @Valid EventUpdateRequest dto,
            @RequestPart(value = "eventImage", required = false) MultipartFile image
    ) {
        return ResponseEntity.ok(eventUseCase.update(id, dto));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<EventResponse> updateJson(
            @PathVariable Long id,
            @RequestBody @Valid EventUpdateRequest dto
    ) {
        return ResponseEntity.ok(eventUseCase.update(id, dto));
    }

    @PostMapping("/delete/{id}")
    public ResponseEntity<Void> deleteEvent(@PathVariable Long id) {
        eventUseCase.delete(id);
        return ResponseEntity.noContent().build();
    }
}
