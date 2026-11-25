package com.noljo.nolzo.event.service;

import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.application.port.out.EventImageUploadPort;
import com.noljo.nolzo.event.application.port.out.EventLocalCachePort;
import com.noljo.nolzo.event.dto.EventRequest;
import com.noljo.nolzo.event.dto.EventRecommendRequest;
import com.noljo.nolzo.event.dto.EventRecommendResponse;
import com.noljo.nolzo.event.dto.EventResponse;
import com.noljo.nolzo.event.dto.EventUpdateRequest;
import com.noljo.nolzo.event.entity.Event;
import com.noljo.nolzo.event.entity.EventCategory;
import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import com.noljo.nolzo.schedule.entity.Schedule;
import com.noljo.nolzo.seat.application.port.in.SeatUseCase;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventService implements EventUseCase {

    private static final int SIZE = 12;
    private static final String SORT_BY_DATE = "createdAt";
    private final EventPersistencePort eventPersistencePort;
    private final SeatUseCase seatUseCase;
    private final EventImageUploadPort eventImageUploadPort;
    private final EventRecommendService eventRecommendService;
    private final EventViewCountBuffer eventViewCountBuffer;
    private final EventCachedQueryService eventCachedQueryService;
    private final EventLocalCachePort eventLocalCachePort;
    private final EntityManager em;

    @Transactional(readOnly = true)
    public Event getEvent(Long id) {
        return eventPersistencePort.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 이벤트가 존재하지 않습니다 id : " + id));
    }

    public List<EventResponse> findAll() {
        return eventCachedQueryService.findAll();
    }

    @Transactional(readOnly = true)
    public Slice<EventResponse> getEventByCategory(EventCategory eventCategory, String condition, int page, Integer age) {
        Pageable pageable = PageRequest.of(page, SIZE, getCondition(condition));
        if (age != null) {
            return eventPersistencePort.findByEventCategoryAndAgeLimitLessThanEqual(eventCategory, age, pageable)
                    .map(EventResponse::from);
        }
        return eventPersistencePort.findAllByEventCategory(eventCategory, pageable)
                .map(EventResponse::from);
    }

    private Sort getCondition(String condition) {
        return switch (condition) {
            case "reviewCount" -> Sort.by(Sort.Direction.DESC, "viewCount");
            case "reviewStar"  -> Sort.by(Sort.Direction.DESC, "ratingAvg");
            case "ranking"     -> Sort.by(Sort.Direction.DESC, "viewCount");
            default            -> Sort.by(Sort.Direction.DESC, SORT_BY_DATE);
        };
    }

    @Transactional
    public EventResponse save(EventRequest dto, MultipartFile image) {
        String imageUrl = null;

        if (image != null && !image.isEmpty()) {
            try {
                imageUrl = eventImageUploadPort.upload(image, "event-images");
            } catch (IOException e) {
                throw new RuntimeException("S3 이미지 업로드 실패: " + e.getMessage(), e);
            }
        }

        Event event = dto.toEntity(imageUrl);
        Event saved = eventPersistencePort.save(event);

        saved.getSchedules().forEach(schedule -> seatUseCase.createSeats(schedule.getId()));

        afterCommit(this::evictAllCaches);

        return EventResponse.from(saved);
    }

    public EventResponse findById(Long eventId) {
        EventResponse event = eventCachedQueryService.findById(eventId);
        recordView(eventId);
        return event;
    }

    @Override
    public void recordView(Long eventId) {
        eventViewCountBuffer.increment(eventId);
    }

    @Transactional
    public void delete(Long id) {
        getEvent(id);
        eventPersistencePort.deleteById(id);
        afterCommit(() -> evictCaches(id));
    }

    @Transactional(readOnly = true)
    public List<EventResponse> searchEventList(String search) {
        List<Event> events = eventPersistencePort.findByTitleContaining(search);
        return events.stream()
                .map(EventResponse::from)
                .toList();
    }

    @Transactional
    public EventResponse update(Long id, EventUpdateRequest dto) {
        Event original = getEvent(id);
        Set<Long> originalSchedules = original.getSchedules().stream()
                .map(Schedule::getId)
                .collect(Collectors.toSet());

        original.updateFrom(dto);

        em.flush();

        original.getSchedules().stream()
                .filter(schedule -> !originalSchedules.contains(schedule.getId()))
                .forEach(schedule -> seatUseCase.createSeats(schedule.getId()));

        afterCommit(() -> evictCaches(id));

        return EventResponse.from(original);
    }

    @Transactional(readOnly = true)
    public List<EventResponse> getTop10ByCategory(EventCategory category) {
        List<Event> eventList = eventPersistencePort.findTop10ByEventCategoryOrderByViewCountDesc(category);
        return eventList.stream()
                .map(EventResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EventResponse> getTop6PopularEvents() {
        List<Event> popularEvents = eventPersistencePort.findTop6ByOrderByViewCountDesc();
        return popularEvents.stream()
                .map(EventResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public EventRecommendResponse recommendEvents(EventRecommendRequest request) {
        return eventRecommendService.recommend(request);
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    private void evictCaches(Long eventId) {
        eventCachedQueryService.evict(eventId);
        eventLocalCachePort.evict(eventId);
        eventLocalCachePort.evictAll();
    }

    private void evictAllCaches() {
        eventCachedQueryService.evictAll();
        eventLocalCachePort.evictAll();
    }
}
