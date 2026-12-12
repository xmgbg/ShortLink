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

package com.nageoffer.shortlink.project.mq.consumer;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.StatsMetrics;
import com.nageoffer.shortlink.project.mq.handler.ShortLinkStatsSaveHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.RedisStreamCommands.XClaimOptions;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_STREAM_GROUP_KEY;
import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_STREAM_TOPIC_KEY;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "short-link.mq.type", havingValue = "redis-stream", matchIfMissing = true)
public class ShortLinkStatsSaveConsumer implements StreamListener<String, MapRecord<String, String, String>> {

    private static final Duration MIN_IDLE = Duration.ofSeconds(30);
    private static final int PAGE_SIZE = 100;

    private final StatsMetrics metrics;
    private final StringRedisTemplate stringRedisTemplate;
    private final ShortLinkStatsSaveHandler shortLinkStatsSaveHandler;
    private String pendingStart = "-";

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        metrics.consume("redis-stream", () -> {
            ShortLinkStatsRecordDTO record = JSON.parseObject(message.getValue().get("statsRecord"), ShortLinkStatsRecordDTO.class);
            if (StrUtil.isBlank(record.getKeys())) {
                record.setKeys("stream:" + message.getId().getValue());
            }
            return shortLinkStatsSaveHandler.actualSaveShortLinkStats(record);
        });
        StreamOperations<String, String, String> stream = stringRedisTemplate.opsForStream();
        if (Long.valueOf(1).equals(stream.acknowledge(SHORT_LINK_STATS_STREAM_GROUP_KEY, message))) {
            stream.delete(message);
        }
    }

    // Redis 5 使用 XPENDING + XCLAIM。分批前移游标，避免坏消息挡住后续待确认记录。
    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    public void recoverPending() {
        StreamOperations<String, String, String> stream = stringRedisTemplate.opsForStream();
        String topic = SHORT_LINK_STATS_STREAM_TOPIC_KEY;
        String group = SHORT_LINK_STATS_STREAM_GROUP_KEY;
        PendingMessages pending = stream.pending(topic, group, Range.closed(pendingStart, "+"), PAGE_SIZE);
        pendingStart = pending.size() == PAGE_SIZE ? pending.get(PAGE_SIZE - 1).getIdAsString() : "-";
        RecordId[] ids = pending.stream()
                .filter(entry -> entry.getElapsedTimeSinceLastDelivery().compareTo(MIN_IDLE) >= 0)
                .map(entry -> entry.getId())
                .toArray(RecordId[]::new);
        if (ids.length == 0) {
            return;
        }
        // Redisson 3.27 的 Spring 适配器从 idle 读取 XCLAIM 的最小空闲时间。
        XClaimOptions options = XClaimOptions.minIdle(MIN_IDLE).ids(ids).idle(MIN_IDLE);
        for (MapRecord<String, String, String> record : stream.claim(topic, group, "stats-consumer", options)) {
            try {
                onMessage(record);
            } catch (RuntimeException ex) {
                log.error("重试统计消息失败，保留待确认记录，id={}", record.getId(), ex);
            }
        }
    }
}
