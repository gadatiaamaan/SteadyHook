package com.gadatiaamaan.steadyhook.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the practice receiver runs. Blank outside the demo, which leaves this whole package switched off. */
@ConfigurationProperties("steadyhook.demo")
public record DemoProperties(String receiverUrl, String secret) {

    public static final String ENABLED = "'${steadyhook.demo.receiver-url:}' != ''";
}
