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

package com.nageoffer.shortlink.project.mq.producer;

import com.alibaba.fastjson2.JSON;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.ShortLinkStatsProducer;
import com.nageoffer.shortlink.project.mq.StatsMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_STREAM_TOPIC_KEY;

/**
 * 短链接统计 Redis Stream 消息生产者
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${short-link.mq.type:redis-stream}' == 'redis-stream' or '${short-link.mq.type:redis-stream}' == 'both'")
public class RedisStreamStatsProducer implements ShortLinkStatsProducer {

    private final StatsMetrics metrics;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void send(ShortLinkStatsRecordDTO statsRecord) {
        try {
            Map<String, String> message = Map.of("statsRecord", JSON.toJSONString(statsRecord));
            if (stringRedisTemplate.opsForStream().add(SHORT_LINK_STATS_STREAM_TOPIC_KEY, message) == null) {
                throw new IllegalStateException("Stream 未返回消息 ID");
            }
            metrics.sent("redis-stream", statsRecord.getKeys(), true);
        } catch (RuntimeException ex) {
            metrics.sent("redis-stream", statsRecord.getKeys(), false);
            log.error("统计消息写入 Stream 失败，eventKey={}", statsRecord.getKeys(), ex);
        }
    }
}
