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

import com.nageoffer.shortlink.project.dto.biz.ShortLinkStatsRecordDTO;
import com.nageoffer.shortlink.project.mq.ShortLinkStatsProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 短链接统计双写生产者，用于 RocketMQ 迁移期间比对两套链路的数据一致性
 * 双跑期间只有 RocketMQ 消费者生效，Redis Stream 仅累计消息供对账，窗口结束后需要用 XTRIM 清理
 */
@Slf4j
@Primary
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "short-link.mq.type", havingValue = "both")
public class BothStatsProducer implements ShortLinkStatsProducer {

    private final RedisStreamStatsProducer redisStreamStatsProducer;
    private final RocketMqStatsProducer rocketMqStatsProducer;

    @Override
    public void send(ShortLinkStatsRecordDTO statsRecord) {
        try {
            rocketMqStatsProducer.send(statsRecord);
        } catch (Throwable ex) {
            log.error("双跑模式 RocketMQ 投递异常，消息标识：{}", statsRecord.getKeys(), ex);
        }
        try {
            redisStreamStatsProducer.send(statsRecord);
        } catch (Throwable ex) {
            log.error("双跑模式 Redis Stream 投递异常，消息标识：{}", statsRecord.getKeys(), ex);
        }
    }
}
