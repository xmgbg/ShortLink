/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.nageoffer.shortlink.project.mq;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.function.BooleanSupplier;

/**
 * 指标仅使用有限的通道和结果标签。按事件对账时临时开启本类 DEBUG 日志。
 */
@Slf4j
@Component
public class StatsMetrics {

    private final MeterRegistry registry;

    public StatsMetrics(ObjectProvider<MeterRegistry> registries) {
        registry = registries.getIfAvailable(() -> Metrics.globalRegistry);
    }

    public void generated(String key) {
        registry.counter("short.link.stats.generated").increment();
        log.debug("stats-event generated {}", key);
    }

    public void sent(String channel, String key, boolean success) {
        String result = success ? "success" : "failure";
        registry.counter("short.link.stats.send", "channel", channel, "result", result).increment();
        log.debug("stats-event {}-{} {}", channel, result, key);
    }

    public void consume(String channel, BooleanSupplier persist) {
        Timer.Sample sample = Timer.start(registry);
        String result = "failure";
        try {
            result = persist.getAsBoolean() ? "success" : "duplicate";
        } finally {
            sample.stop(registry.timer("short.link.stats.consume", "channel", channel, "result", result));
        }
    }
}
