package org.telegram.ui;

import java.io.EOFException;
import java.util.ArrayList;

public class ColdStorageRangesTest {
    private static void cleared(byte[] bytes) {
        for (byte b : bytes) assert b == 0;
    }

    public static void main(String[] args) throws Exception {
        final int block = ColdStorageRanges.BLOCK;
        long size = 4L * 1024 * 1024 * 1024 + 113;
        ArrayList<Long> offsets = new ArrayList<>();
        byte[][] last = new byte[1][];
        ColdStorageRanges ranges = new ColdStorageRanges((offset, len) -> {
            assert offset % ColdStorageRanges.ALIGNMENT == 0;
            assert len == block - offset % block;
            if (last[0] != null) cleared(last[0]);
            offsets.add(offset);
            byte[] data = new byte[(int) Math.min(size - offset, len)];
            for (int i = 0; i < data.length; i++) data[i] = (byte) (offset + i);
            return last[0] = data;
        });
        byte[] result = new byte[512];
        assert ranges.open(size, 0, -1) == size;
        assert offsets.isEmpty();
        assert ranges.read(result, 0, 0) == 0;
        assert ranges.read(result, 0, 512) == 512;
        assert ranges.read(result, 0, 128) == 128;
        assert offsets.size() == 1;
        ranges.close();
        cleared(last[0]);
        assert ranges.read(result, 0, 1) == -1;
        assert ranges.open(size, size - 12, -1) == 12;
        assert ranges.read(result, 0, 512) == 12;
        assert result[0] == (byte) (size - 12);
        assert offsets.size() == 2 && offsets.get(1) == size - 113;
        cleared(last[0]);
        assert ranges.open(size, block - 5, 15) == 15;
        assert ranges.read(result, 0, 512) == 5;
        assert ranges.read(result, 5, 507) == 10;
        assert ranges.read(result, 0, 512) == -1;
        for (int i = 0; i < 15; i++) assert result[i] == (byte) (i - 5);
        cleared(last[0]);
        try { ranges.open(size, size + 1, -1); throw new AssertionError(); }
        catch (EOFException expected) {}
        // Short responses before EOF must continue, not request the same prefix.
        final int shortSize = block / 2;
        final long total = block * 3L + 51;
        ArrayList<Long> shortOffsets = new ArrayList<>();
        ColdStorageRanges partial = new ColdStorageRanges((offset, len) -> {
            assert offset % ColdStorageRanges.ALIGNMENT == 0;
            shortOffsets.add(offset);
            byte[] data = new byte[(int) Math.min(shortSize, Math.min(len, total - offset))];
            for (int i=0;i<data.length;i++) data[i]=(byte)(offset+i);
            return data;
        });
        partial.open(total, 0, -1);
        long read = 0;
        int n;
        while ((n=partial.read(result, 0, result.length)) != -1) {
            for (int i=0;i<n;i++) assert result[i]==(byte)(read+i);
            read+=n;
        }
        assert read==total;
        assert shortOffsets.get(1)==shortSize;
        partial.close();
        System.out.println("PASS demand-only reads, seeks beyond 4 GiB, block boundaries, EOF and memory clearing");
    }
}
