package com.apiwatch.history;

import java.io.IOException;
import java.nio.channels.*;
import java.nio.file.*;

/** Cooperative cross-process lock for monitoring, notification flush and history cleanup. */
public final class WriterLock implements AutoCloseable {
    private final FileChannel channel;
    private final FileLock lock;
    private WriterLock(FileChannel channel, FileLock lock) { this.channel=channel; this.lock=lock; }
    public static WriterLock acquire(Path database) throws IOException {
        // Never delete the lock file: a second process might hold the old inode.
        Path path=database.resolveSibling(database.getFileName()+".writer.lock");
        var channel=FileChannel.open(path,StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        try {
            FileLock lock;
            try { lock=channel.tryLock(); } catch(OverlappingFileLockException e) { lock=null; }
            if(lock==null) throw new IllegalArgumentException("Another APIWatch writer is active for this database. Stop it before retrying.");
            return new WriterLock(channel,lock);
        } catch(IOException | RuntimeException e) { try {channel.close();}catch(IOException close){e.addSuppressed(close);} throw e; }
    }
    @Override public void close() throws IOException { try {lock.release();}finally{channel.close();} }
}
