package com.kntrel.mc.underilla.core.api.scope;

import com.kntrel.mc.underilla.core.api.Block;
import com.kntrel.mc.underilla.core.api.ID;
import com.kntrel.mc.underilla.core.api.State;
import java.util.Objects;

/** Read-only properties and global coordinates of one block at the time it is evaluated. */
public record BlockSnapshot(
        int x,
        int y,
        int z,
        ID id,
        boolean isAir,
        boolean isSolid,
        boolean isLiquid,
        boolean isWaterloggable,
        boolean isLegal,
        State state
) {

    public BlockSnapshot {
        Objects.requireNonNull(state, "state");
    }

    /** Creates a snapshot for callers that have no block state available. */
    public BlockSnapshot(int x, int y, int z, ID id, boolean isAir, boolean isSolid, boolean isLiquid,
                         boolean isWaterloggable, boolean isLegal) {
        this(x, y, z, id, isAir, isSolid, isLiquid, isWaterloggable, isLegal, State.empty());
    }

    /** Captures a block's current values, or null when the block is unavailable. */
    public static BlockSnapshot of(Block block) {
        return block == null ? null : new BlockSnapshot(block.x(), block.y(), block.z(), block.id(),
                block.isAir(), block.isSolid(), block.isLiquid(), block.isWaterloggable(), block.isLegal(),
                block.state());
    }
}
