package com.gadatiaamaan.steadyhook.dispatch;

/** A delivery that has been reserved and is about to go on Kafka. */
public record DispatchedDelivery(long id, int dispatchNumber) {
}
