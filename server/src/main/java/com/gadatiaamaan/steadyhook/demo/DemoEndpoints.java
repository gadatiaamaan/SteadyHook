package com.gadatiaamaan.steadyhook.demo;

import com.gadatiaamaan.steadyhook.endpoint.EndpointRepository;
import com.gadatiaamaan.steadyhook.endpoint.NewEndpoint;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/** Adds two endpoints to an empty database, so there is something to try right away. */
@Component
@ConditionalOnExpression(DemoProperties.ENABLED)
public class DemoEndpoints implements ApplicationRunner {

    private final EndpointRepository endpoints;
    private final DemoProperties demo;

    public DemoEndpoints(EndpointRepository endpoints, DemoProperties demo) {
        this.endpoints = endpoints;
        this.demo = demo;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (endpoints.findAll().isEmpty()) {
            add("Text reminders", "/reminders");
            add("Volunteer schedule", "/schedule");
        }
    }

    private void add(String name, String path) {
        endpoints.create(new NewEndpoint(name, demo.receiverUrl() + path, List.of("*")), demo.secret());
    }
}
