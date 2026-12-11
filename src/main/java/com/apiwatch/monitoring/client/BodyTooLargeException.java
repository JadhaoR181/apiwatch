package com.apiwatch.monitoring.client;
import java.io.IOException;
public final class BodyTooLargeException extends IOException {
    public BodyTooLargeException() { super("Response exceeds 256 KiB."); }
}
