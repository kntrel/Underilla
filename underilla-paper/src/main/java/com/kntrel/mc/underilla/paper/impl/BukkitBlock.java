package com.kntrel.mc.underilla.paper.impl;

import com.kntrel.mc.underilla.core.api.Block;
import com.kntrel.mc.underilla.core.api.ID;
import com.kntrel.mc.underilla.core.api.State;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Registry;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;

public class BukkitBlock implements Block {
    private int x;
    private int y;
    private int z;

    @Override public int x() { return x; }
    @Override public int y() { return y; }
    @Override public int z() { return z; }


    private static final Set<ID> LIQUID_BLOCKS = Set.of(
            ID.of("water"), ID.of("lava"), ID.of("bubble_column"), ID.of("seagrass"),
            ID.of("tall_seagrass"), ID.of("kelp"), ID.of("kelp_plant"));
    // FIELDS
    private BlockData blockData_;
    private volatile CachedState cachedState;
    private Optional<ID> spawnedType;


    // CONSTRUCTORS
    public BukkitBlock(BlockData blockData) {
        this.blockData_ = blockData;
        this.spawnedType = Optional.empty();
    }


    public BukkitBlock(BlockData blockData, int x, int y, int z) {
        this(blockData);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public BukkitBlock(BukkitBlock original, int x, int y, int z) {
        this(original.blockData_.clone(), x, y, z);
        this.spawnedType = original.spawnedType;
    }

    // GETTERS
    public BlockData getBlockData() { return this.blockData_; }

    public Optional<ID> getSpawnedType() { return this.spawnedType; }
    public void setSpawnedType(String spawnedType) {
        ID id = ID.of(spawnedType);
        if (Registry.ENTITY_TYPE.get(BukkitIDs.toKey(id)) == null) {
            throw new IllegalArgumentException("Unknown Bukkit entity type: " + id);
        }
        this.spawnedType = Optional.of(id);
    }

    // IMPLEMENTATIONS
    @Override
    public BukkitBlock clone() {
        BukkitBlock block = new BukkitBlock(this.blockData_.clone());
        block.spawnedType = this.spawnedType;
        block.x = x;
        block.y = y;
        block.z = z;
        return block;
    }

    @Override
    public boolean isAir() { return this.blockData_.getMaterial().isAir(); }

    @Override
    public boolean isSolid() { return this.blockData_.getMaterial().isSolid(); }

    @Override
    public boolean isLiquid() {
        return LIQUID_BLOCKS.contains(id()) || isWaterLogged();
    }

    @Override
    public boolean isWaterloggable() { return this.blockData_ instanceof Waterlogged; }

    public boolean isWaterLogged() { return this.blockData_ instanceof Waterlogged waterlogged && waterlogged.isWaterlogged(); }

    @Override
    public void waterlog() {
        if (this.isAir()) {
            this.blockData_ = Registry.BLOCK.getOrThrow(BukkitIDs.toKey(ID.of("water"))).createBlockData();
            return;
        }
        if (!(this.blockData_ instanceof Waterlogged waterlogged)) {
            return;
        }
        waterlogged.setWaterlogged(true);
        this.blockData_ = waterlogged;
    }

    @Override
    public ID id() {
        return BukkitIDs.from(blockData_.getMaterial().asBlockType().getKey());
    }

    @Override
    public State state() {
        // Include default properties when Bukkit parsed the block from a partial state string.
        String serialized = blockData_.getAsString(false);
        // BlockData can also change through getBlockData(), so check the serialized value on each read.
        CachedState cached = cachedState;
        if (cached != null && cached.serialized().equals(serialized)) {
            return cached.state();
        }

        State state = parseState(serialized);
        cachedState = new CachedState(serialized, state);
        return state;
    }

    private static State parseState(String serialized) {
        int start = serialized.indexOf('[');
        if (start == -1 || start == serialized.length() - 2) {
            return State.empty();
        }

        Map<String, String> properties = new HashMap<>();
        String propertyList = serialized.substring(start + 1, serialized.length() - 1);
        for (String property : propertyList.split(",")) {
            int separator = property.indexOf('=');
            properties.put(property.substring(0, separator), property.substring(separator + 1));
        }
        return new State(properties);
    }

    private record CachedState(String serialized, State state) {}

    @Override
    public boolean isLegal() {
        return true;
    }

    public org.bukkit.Material getMaterial() { return this.blockData_.getMaterial(); }
}
