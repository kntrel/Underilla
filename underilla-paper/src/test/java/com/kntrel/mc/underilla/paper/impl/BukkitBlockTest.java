package com.kntrel.mc.underilla.paper.impl;

import com.kntrel.mc.underilla.core.api.State;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BukkitBlockTest {

    @Test
    void capturesCompleteCurrentState() {
        var serialized = new AtomicReference<>("minecraft:oak_stairs[facing=north,half=bottom,waterlogged=false]");
        var block = new BukkitBlock(blockData(serialized));

        State captured = block.state();
        assertEquals("north", captured.getStringOrThrow("facing"));
        assertEquals("bottom", captured.getStringOrThrow("half"));
        assertFalse(captured.getBooleanOrThrow("waterlogged"));
        assertSame(captured, block.state());

        serialized.set("minecraft:oak_stairs[facing=north,half=bottom,waterlogged=true]");
        State updated = block.state();
        assertTrue(updated.getBooleanOrThrow("waterlogged"));
        assertSame(updated, block.state());
        assertFalse(captured.getBooleanOrThrow("waterlogged"));
    }

    @Test
    void returnsEmptyStateForBlocksWithoutProperties() {
        var block = new BukkitBlock(blockData(new AtomicReference<>("minecraft:stone")));
        assertTrue(block.state().isEmpty());
    }

    private static BlockData blockData(AtomicReference<String> serialized) {
        return (BlockData) Proxy.newProxyInstance(BlockData.class.getClassLoader(), new Class<?>[]{BlockData.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getAsString") && method.getParameterCount() == 1) {
                        assertEquals(Boolean.FALSE, args[0]);
                        return serialized.get();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
