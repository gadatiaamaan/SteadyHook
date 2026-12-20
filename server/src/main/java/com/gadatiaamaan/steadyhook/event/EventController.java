package com.gadatiaamaan.steadyhook.event;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService events;

    public EventController(EventService events) {
        this.events = events;
    }

    public record EventBatch(@NotEmpty @Size(max = 1000) List<@Valid NewEvent> events) {
    }

    /** 202 means the event is saved and will be delivered, not that it has been delivered already. */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    AcceptedEvent accept(@Valid @RequestBody NewEvent event) {
        return events.accept(List.of(event)).getFirst();
    }

    /** Accepts the whole batch or none of it. */
    @PostMapping("/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    List<AcceptedEvent> acceptBatch(@Valid @RequestBody EventBatch batch) {
        return events.accept(batch.events());
    }
}
