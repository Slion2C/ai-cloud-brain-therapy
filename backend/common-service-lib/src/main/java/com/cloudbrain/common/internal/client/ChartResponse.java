package com.cloudbrain.common.internal.client;

import java.util.List;

public record ChartResponse(String title, String chartType, String unit, List<String> labels,
                            List<ChartSeries> series) {

    public record ChartSeries(String name, List<Long> data) {
    }
}
