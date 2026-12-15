package com.kntrel.mc.underilla.config.model;

import com.kntrel.mc.underilla.config.context.BlockContext;
import com.kntrel.mc.underilla.config.context.DualBlockContext;
import java.util.Objects;

public record MergeConfig(Strategy strategy, Absolute absolute, Terrain terrain) {
    public MergeConfig {
        Objects.requireNonNull(strategy, "strategy");
        Objects.requireNonNull(absolute, "absolute");
        Objects.requireNonNull(terrain, "terrain");
    }

    public enum Strategy { TERRAIN, ABSOLUTE, NONE }

    public record Absolute(int boundary, int depth) {
        public Absolute {
            if (depth < 0) throw new IllegalArgumentException("absolute.depth must not be negative");
        }
    }

    public record Terrain(int depth, AdaptiveDepth adaptiveDepth, Selector<BlockContext> notGroundIf,
                          Selector<DualBlockContext> keepIf) {
        public Terrain {
            if (depth < 0) throw new IllegalArgumentException("terrain.depth must not be negative");
            Objects.requireNonNull(adaptiveDepth, "adaptive-depth");
            Objects.requireNonNull(notGroundIf, "not-ground-if");
            Objects.requireNonNull(keepIf, "keep-if");
            if (adaptiveDepth.minHiddenDepth() > depth) {
                throw new IllegalArgumentException("min-hidden-depth must not exceed terrain.depth");
            }
        }
    }

    public record AdaptiveDepth(boolean enabled, int maxDepth, int minHiddenDepth) {
        public AdaptiveDepth {
            if (maxDepth < 0 || minHiddenDepth < 0 || minHiddenDepth > maxDepth) {
                throw new IllegalArgumentException("Adaptive depths must satisfy 0 <= min-hidden-depth <= max-depth");
            }
        }
    }
}
