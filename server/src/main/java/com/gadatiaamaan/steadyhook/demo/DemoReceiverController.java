package com.gadatiaamaan.steadyhook.demo;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/** Lets the dashboard break and fix the practice receiver. */
@RestController
@RequestMapping("/api/demo/receiver")
@ConditionalOnExpression(DemoProperties.ENABLED)
public class DemoReceiverController {

    private final RestClient receiver;

    public DemoReceiverController(DemoProperties demo) {
        this.receiver = RestClient.create(demo.receiverUrl());
    }

    @GetMapping
    JsonNode status() {
        return receiver.get().uri("/control").retrieve().body(JsonNode.class);
    }

    @PutMapping
    JsonNode change(@RequestBody JsonNode change) {
        return receiver.put().uri("/control").contentType(MediaType.APPLICATION_JSON).body(change)
                .retrieve().body(JsonNode.class);
    }
}
