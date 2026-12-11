package com.darkhunter.voxelshift.client;

final class StudioScrollbar {
    private StudioScrollbar() {}

    static int thumbHeight(int trackHeight, int visibleRows, int maxRow) {
        return Math.min(trackHeight, Math.max(10, trackHeight * visibleRows / (visibleRows + maxRow)));
    }

    static int thumbOffset(int travel, int row, int maxRow) {
        return maxRow == 0 ? 0 : (int) Math.round((double) travel * row / maxRow);
    }

    static int rowAt(int thumbOffset, int travel, int maxRow) {
        if (travel <= 0 || maxRow == 0) return 0;
        return (int) Math.round((double) Math.clamp(thumbOffset, 0, travel) * maxRow / travel);
    }
}
