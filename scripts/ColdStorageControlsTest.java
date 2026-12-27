package org.telegram.ui;

import java.util.Arrays;

public class ColdStorageControlsTest {
    public static void main(String[] args) {
        assert ColdStorageControls.seek(1000, 90000, -150, 300) == 0;
        assert ColdStorageControls.seek(0, 90000, 150, 300) == 45000;
        assert ColdStorageControls.seek(500000, 600000, 300, 300) == 600000;
        assert ColdStorageControls.seek(300000, 600000, -150, 300) == 240000;
        assert ColdStorageControls.pan(-150, 100, 200, 1) == 0;
        assert ColdStorageControls.pan(500, 100, 200, 4) == 100;
        assert ColdStorageControls.pan(-500, 200, 200, 3) == -200;
        assert ColdStorageControls.clamp(2.7f, 0, 2) == 2;
        assert ColdStorageControls.clamp(-.5f, .02f, 1) == .02f;
        assert Arrays.equals(ColdStorageControls.range(null, 200), new long[]{0,199});
        assert Arrays.equals(ColdStorageControls.range("bytes=100-", 200), new long[]{100,199});
        assert Arrays.equals(ColdStorageControls.range("bytes=-12", 200), new long[]{188,199});
        assert Arrays.equals(ColdStorageControls.range("bytes=9-11", 200), new long[]{9,11});
        assert Arrays.equals(ColdStorageControls.range("bytes=99-210", 200), new long[]{99,199});
        for (String invalid : new String[]{"bytes=-", "bytes=300-", "bytes=1-0", "bytes=-0", "bytes=0-1,3-4"})
            assert ColdStorageControls.range(invalid, 200) == null;
        System.out.println("PASS seek bounds, zoomed panning, volume and brightness limits, Cast byte ranges");
    }
}
