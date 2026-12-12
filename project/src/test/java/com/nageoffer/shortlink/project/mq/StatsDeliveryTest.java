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

import com.alibaba.fastjson2.JSON;
import com.nageoffer.shortlink.project.config.StatsMqAutoConfigurationFilter;
import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.consumer.RocketMqStatsConsumer;
import com.nageoffer.shortlink.project.mq.consumer.ShortLinkStatsSaveConsumer;
import com.nageoffer.shortlink.project.mq.handler.ShortLinkStatsSaveHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_STREAM_GROUP_KEY;
import static com.nageoffer.shortlink.project.common.constant.RedisKeyConstant.SHORT_LINK_STATS_STREAM_TOPIC_KEY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatsDeliveryTest {

    private final ShortLinkStatsSaveHandler handler = mock(ShortLinkStatsSaveHandler.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final StatsMetrics metrics = new StatsMetrics(new StaticListableBeanFactory(
            Map.of("registry", registry)).getBeanProvider(io.micrometer.core.instrument.MeterRegistry.class));
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ShortLinkStatsSaveConsumer stream = new ShortLinkStatsSaveConsumer(metrics, redis, handler);
    private final RocketMqStatsConsumer rocket = new RocketMqStatsConsumer(metrics, handler);

    @Test
    void defaultModeExcludesOnlyRocketMqEvenWithProducerProperties() {
        StatsMqAutoConfigurationFilter filter = new StatsMqAutoConfigurationFilter();
        MockEnvironment env = new MockEnvironment().withProperty("rocketmq.name-server", "localhost:9876")
                .withProperty("rocketmq.producer.group", "test");
        String[] candidates = {RocketMQAutoConfiguration.class.getName(), "other", null};
        filter.setEnvironment(env);
        assertArrayEquals(new boolean[]{false, true, true}, filter.match(candidates, null));
        for (String mode : new String[]{"rocketmq", "both"}) {
            filter.setEnvironment(env.withProperty("short-link.mq.type", mode));
            assertTrue(filter.match(candidates, null)[0]);
        }
        assertThrows(IllegalArgumentException.class, () ->
                filter.setEnvironment(env.withProperty("short-link.mq.type", "typo")));
    }

    @Test
    void retryAndStreamFallbackKeepTheOriginalEventKey() {
        ShortLinkStatsRecordDTO event = ShortLinkStatsRecordDTO.builder().keys("visit-1").build();
        MessageExt message = new MessageExt();
        message.setBody(JSON.toJSONBytes(event));
        when(handler.actualSaveShortLinkStats(event))
                .thenThrow(new IllegalStateException("retry")).thenReturn(true, false);
        assertThrows(IllegalStateException.class, () -> rocket.onMessage(message));
        message.setReconsumeTimes(3);
        rocket.onMessage(message);

        MapRecord<String, String, String> record = record(event);
        StreamOperations<String, String, String> ops = mock(StreamOperations.class);
        when(redis.<String, String>opsForStream()).thenReturn(ops);
        when(ops.acknowledge(SHORT_LINK_STATS_STREAM_GROUP_KEY, record)).thenReturn(1L);
        stream.onMessage(record);
        verify(handler, times(3)).actualSaveShortLinkStats(event);
        var order = inOrder(ops);
        order.verify(ops).acknowledge(SHORT_LINK_STATS_STREAM_GROUP_KEY, record);
        order.verify(ops).delete(record);
        for (String result : new String[]{"failure", "success", "duplicate"}) {
            assertEquals(1, registry.get("short.link.stats.consume").tag("result", result).timer().count());
        }
    }

    @Test
    void legacyStreamFailureKeepsPendingRecord() {
        var record = record(new ShortLinkStatsRecordDTO());
        when(handler.actualSaveShortLinkStats(any())).thenThrow(new IllegalStateException("rollback"));
        assertThrows(IllegalStateException.class, () -> stream.onMessage(record));
        verify(handler).actualSaveShortLinkStats(argThat(event -> "stream:123-0".equals(event.getKeys())));
        verifyNoInteractions(redis);
    }

    private MapRecord<String, String, String> record(ShortLinkStatsRecordDTO event) {
        return MapRecord.create(SHORT_LINK_STATS_STREAM_TOPIC_KEY, Map.of("statsRecord", JSON.toJSONString(event)))
                .withId(RecordId.of("123-0"));
    }
}
