package org.telegram.ui;

import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;

// A single aligned window. Never read ahead independently of the decoder.
final class ColdStorageRanges {
    interface Fetch { byte[] read(long offset, int length) throws IOException; }
    static final int BLOCK = 256 * 1024;
    private final Fetch fetch;
    private long position, remaining, start;
    private byte[] block;

    ColdStorageRanges(Fetch fetch) {
        this.fetch = fetch;
    }

    long open(long size, long offset, long length) throws IOException {
        close();
        if (offset < 0 || offset > size || length < -1) throw new EOFException();
        position = offset;
        remaining = length == -1 ? size - offset : Math.min(length, size - offset);
        return remaining;
    }

    int read(byte[] target, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (remaining == 0) return -1;
        if (block == null || position >= start + block.length) {
            clear();
            start = position - position % BLOCK;
            block = fetch.read(start, BLOCK);
            if (block == null || block.length <= position - start) throw new EOFException();
        }
        int index = (int) (position - start);
        int count = (int) Math.min(remaining, Math.min(length, block.length - index));
        System.arraycopy(block, index, target, offset, count);
        position += count;
        remaining -= count;
        if (remaining == 0 || position == start + block.length) clear();
        return count;
    }

    private void clear() {
        if (block != null) Arrays.fill(block, (byte) 0);
        block = null;
    }

    void close() {
        remaining = 0;
        clear();
    }
}
