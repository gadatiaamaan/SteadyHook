package com.gadatiaamaan.steadyhook.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    /** Each message is a delivery that is ready to send: the key is its ID, and the value is its dispatch number. */
    public static final String DELIVERIES_TOPIC = "steadyhook.deliveries";

    /** The most workers that can share the topic, counting every server. */
    private static final int PARTITIONS = 12;

    @Bean
    NewTopic deliveriesTopic() {
        return TopicBuilder.name(DELIVERIES_TOPIC).partitions(PARTITIONS).replicas(1).build();
    }
}
