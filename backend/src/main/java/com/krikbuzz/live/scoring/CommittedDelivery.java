package com.krikbuzz.live.scoring;

/** In-process notification. Consumers must enqueue slow work and recover gaps from replay. */
public record CommittedDelivery(String matchId, MatchLedger.Ball ball) {}
