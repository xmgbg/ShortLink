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

package com.nageoffer.shortlink.project.mq.idempotent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 消息队列幂等处理器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageQueueIdempotentHandler {

    private final StringRedisTemplate stringRedisTemplate;

    private static final String IDEMPOTENT_KEY_PREFIX = "short-link:idempotent:";

    // 只缓存已提交事件。并发与崩溃重放由数据库唯一索引裁决，无需等待占位过期。
    public boolean isAccomplish(String eventKey) {
        try {
            return Objects.equals(stringRedisTemplate.opsForValue().get(IDEMPOTENT_KEY_PREFIX + eventKey), "1");
        } catch (RuntimeException ex) {
            log.warn("读取统计完成标记失败，改由数据库判重，eventKey={}", eventKey, ex);
            return false;
        }
    }

    public void setAccomplish(String eventKey) {
        try {
            stringRedisTemplate.opsForValue().set(IDEMPOTENT_KEY_PREFIX + eventKey, "1", 24, TimeUnit.HOURS);
        } catch (RuntimeException ex) {
            log.warn("统计已提交，缓存完成标记失败，eventKey={}", eventKey, ex);
        }
    }
}
