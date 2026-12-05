package com.wikmind.worker.normalization.model;

import java.util.List;

public record Section(List<String> headingPath, int level, List<Block> blocks) {
    public Section {
        headingPath = List.copyOf(headingPath);
        blocks = List.copyOf(blocks);
    }
}
