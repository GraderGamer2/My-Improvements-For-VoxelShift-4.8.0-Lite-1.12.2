package com.darkhunter.voxelshift.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudioScrollbarTest {
    @Test
    void draggingCanReachBothEndsAndTrackClicksMatchTheThumb() {
        int max = 50;
        int height = 210;
        int thumb = StudioScrollbar.thumbHeight(height, 11, max);
        int travel = height - thumb;
        assertEquals(0, StudioScrollbar.rowAt(-30, travel, max));
        assertEquals(max, StudioScrollbar.rowAt(travel + 30, travel, max));
        for (int row = 0; row <= max; row++) {
            int offset = StudioScrollbar.thumbOffset(travel, row, max);
            assertEquals(row, StudioScrollbar.rowAt(offset, travel, max));
        }
    }

    @Test
    void aShortCatalogHasNoScrollRange() {
        assertEquals(100, StudioScrollbar.thumbHeight(100, 5, 0));
        assertEquals(0, StudioScrollbar.thumbOffset(0, 0, 0));
        assertEquals(0, StudioScrollbar.rowAt(80, 0, 0));
        assertTrue(StudioScrollbar.thumbHeight(150, 5, 50_000) >= 10);
    }
}
