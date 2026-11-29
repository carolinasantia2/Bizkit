package com.bizkit.common.model;

// One timing result for the efficiency comparison.

public record SortTiming(String algorithm, int itemCount, int elapsedMicros) {

    public SortTiming {
        
    }
}
