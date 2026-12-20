package com.gadatiaamaan.steadyhook.endpoint;

import com.gadatiaamaan.steadyhook.sending.AddressGuard;
import com.gadatiaamaan.steadyhook.sending.WebhookSigner;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/endpoints")
public class EndpointController {

    private final EndpointRepository endpoints;
    private final AddressGuard addressGuard;

    public EndpointController(EndpointRepository endpoints, AddressGuard addressGuard) {
        this.endpoints = endpoints;
        this.addressGuard = addressGuard;
    }

    public record CreatedEndpoint(Endpoint endpoint, String secret) {
    }

    public record EndpointChange(@NotNull Boolean enabled) {
    }

    @GetMapping
    List<Endpoint> list() {
        return endpoints.findAll();
    }

    /** The only response that includes the secret. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedEndpoint create(@Valid @RequestBody NewEndpoint newEndpoint) {
        addressGuard.checkUrl(newEndpoint.url());
        String secret = WebhookSigner.newSecret();
        return new CreatedEndpoint(endpoints.create(newEndpoint, secret), secret);
    }

    @PatchMapping("/{id}")
    Endpoint change(@PathVariable long id, @Valid @RequestBody EndpointChange change) {
        requireFound(endpoints.setEnabled(id, change.enabled()));
        return endpoints.find(id).orElseThrow(EndpointController::notFound);
    }

    /** Also deletes the endpoint's deliveries. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        requireFound(endpoints.delete(id));
    }

    private static void requireFound(boolean found) {
        if (!found) {
            throw notFound();
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Endpoint not found");
    }
}
