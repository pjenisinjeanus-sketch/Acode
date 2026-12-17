package com.aeglen.aio.ai;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * An out-of-band advisor, e.g. an optional LLM for chat replies or stuck recovery. Never
 * invoked or awaited on the tick thread: the main loop submits, keeps ticking under
 * deterministic rules, and polls the future at a later tick boundary. Implementations must
 * not block the calling thread in {@link #submit}.
 */
public interface AsyncAdvisor<A extends ToolArguments, R extends Recommendation> {

    String id();

    AdvisorKind kind();

    Class<A> argumentType();

    Class<R> recommendationType();

    Duration budget();

    CompletableFuture<AgentAnswer<R>> submit(ToolCall<A> call);
}
