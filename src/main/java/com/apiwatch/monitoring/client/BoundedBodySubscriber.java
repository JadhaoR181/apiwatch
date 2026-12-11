package com.apiwatch.monitoring.client;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Receives response chunks with backpressure; cancels before copying beyond the cap. */
final class BoundedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
    private final int limit;
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private final CompletableFuture<byte[]> body = new CompletableFuture<>();
    private Flow.Subscription subscription;
    BoundedBodySubscriber(int limit) { this.limit = limit; }
    @Override public CompletionStage<byte[]> getBody() { return body; }
    @Override public void onSubscribe(Flow.Subscription s) {
        if (subscription != null) { s.cancel(); return; }
        subscription = s;
        s.request(1);
    }
    @Override public void onNext(List<ByteBuffer> chunks) {
        if (body.isDone()) return;
        for (ByteBuffer chunk : chunks) {
            if (chunk.remaining() > limit - buffer.size()) {
                body.completeExceptionally(new BodyTooLargeException());
                subscription.cancel();
                return;
            }
            byte[] bytes = new byte[chunk.remaining()];
            chunk.get(bytes);
            buffer.writeBytes(bytes);
        }
        subscription.request(1);
    }
    @Override public void onError(Throwable error) { body.completeExceptionally(error); }
    @Override public void onComplete() { body.complete(buffer.toByteArray()); }
}
