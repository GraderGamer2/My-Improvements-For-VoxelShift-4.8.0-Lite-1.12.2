package com.darkhunter.voxelshift.network;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphTarget;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VoxelShiftNetworkTest {
    @Test
    void typedFormsRoundTripWithRegistryNamesAndFlags() {
        var buffer = Unpooled.buffer();
        try {
            for (var kind : MorphTarget.Kind.values()) {
                var target = new MorphTarget(kind, MorphData.parseKey("minecraft:test"), 0);
                var form = new MorphData(target, 2.0F, kind == MorphTarget.Kind.LIVING, kind != MorphTarget.Kind.LIVING);
                VoxelShiftNetwork.writeForm(buffer, form);
                assertEquals(form, VoxelShiftNetwork.readForm(buffer));
                buffer.clear();
            }
            VoxelShiftNetwork.writeForm(buffer, MorphData.HUMAN);
            assertEquals(MorphData.HUMAN, VoxelShiftNetwork.readForm(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsTruncationInvalidScaleAndUnexpectedData() {
        var buffer = Unpooled.buffer();
        try {
            buffer.writeByte(MorphTarget.Kind.BLOCK.wireId()).writeByte(120).writeZero(6);
            assertNull(VoxelShiftNetwork.readForm(buffer));
            buffer.clear();
            buffer.writeByte(0).writeFloat(Float.NaN).writeByte(0);
            assertNull(VoxelShiftNetwork.readForm(buffer));
            buffer.clear();
            VoxelShiftNetwork.writeForm(buffer, MorphData.HUMAN);
            buffer.writeInt(1);
            assertNull(VoxelShiftNetwork.readForm(buffer));
        } finally {
            buffer.release();
        }
    }
}
