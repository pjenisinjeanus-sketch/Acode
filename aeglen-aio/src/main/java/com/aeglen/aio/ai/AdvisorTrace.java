package com.aeglen.aio.ai;

import java.time.Duration;

/** Last advisor interaction, for the overlay's "Active AI Advisor / Decision" fields. */
public record AdvisorTrace(AdvisorKind kind, String agentId, String outcome, Duration latency, long tick) {
}
